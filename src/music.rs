// Coordinates in the unmirrored camera image. 21 pairs per anatomical hand.
pub type Hand = [f32; 42];
fn tilt(h: &Hand) -> f32 {
    let (a, b) = (h[18], h[26]);
    ((h[0] - h[0].clamp(a.min(b), a.max(b))) / 0.12).clamp(-1., 1.)
}
use crate::pose::Pose;
pub const ID_MASK: u32 = 0x1ffff;
pub fn classify(left: &Hand, right: &Hand, swap: bool, key: u32, patch: u32) -> u32 {
    let chord = if swap { right } else { left };
    let mut a = Pose::read(chord, 1., swap, 0);
    a.filter_chord_thumb(chord);
    let b = Pose::read(if swap { left } else { right }, 1., !swap, 0);
    compose(&a, &b, if swap { left } else { right }, swap, key, patch, 0)
}

fn compose(
    a: &Pose,
    b: &Pose,
    expression: &Hand,
    swap: bool,
    key: u32,
    patch: u32,
    shift: u32,
) -> u32 {
    let d = a.degree();
    let v = (b.mask & 15).count_ones();
    if v == 0 || d == 0 {
        return 0;
    }
    let sign = if swap { -1. } else { 1. };
    let vol = ((0.95 - expression[1]) / 0.9).clamp(0., 1.);
    let filter = 0.5 - 0.5 * sign * tilt(expression);
    let raise = shift & 1 != 0 && a.bottom < 0.50;
    let lower = shift & 2 != 0 && a.bottom >= 0.80;
    d | (a.minor as u32) << 3
        | v << 4
        | (b.mask >> 4) << 7
        | (raise as u32) << 8
        | (key % 12) << 9
        | (patch % 5) << 13
        | (lower as u32) << 16
        | ((vol * 127.) as u32) << 17
        | ((filter * 254.) as u32) << 24
}

#[derive(Default)]
#[repr(C)]
pub struct Interpreter {
    gate: Gate,
    previous: u32,
    last: u64,
}
impl Interpreter {
    #[expect(
        clippy::too_many_arguments,
        reason = "Mirrors the Android JNI frame parameters without allocating an options object"
    )]
    pub fn frame(
        &mut self,
        hands: &[Hand; 2],
        swap: bool,
        key: u32,
        patch: u32,
        ms: u64,
        aspect: f32,
        shift: u32,
    ) -> u64 {
        if ms.saturating_sub(self.last) > 450 {
            *self = Self::default();
        }
        self.last = ms;
        let chord = &hands[swap as usize];
        let mut a = Pose::read(chord, aspect, swap, self.previous);
        let filtered = a.filter_chord_thumb(chord);
        let other = &hands[(!swap) as usize];
        let b = Pose::read(other, aspect, !swap, self.previous >> 8);
        self.previous = a.bits() | (b.bits() << 8) | (a.degree() << 16);
        let raw = compose(&a, &b, other, swap, key, patch, shift);
        let diagnostic = self.previous | ((filtered as u32) << 19);
        (diagnostic as u64) << 32 | self.gate.update(raw, ms) as u64
    }
}
#[derive(Default)]
#[repr(C)]
pub struct Gate {
    candidate: u32,
    current: u32,
    since: u64,
    tilt_since: u64,
    guard_until: u64,
}
impl Gate {
    pub fn update(&mut self, input: u32, ms: u64) -> u32 {
        let id = input & ID_MASK;
        const MODE: u32 = 8;
        const SHAPE: u32 = ID_MASK & !MODE;
        if self.current == 0 {
            self.current = input;
            self.candidate = id;
            self.guard_until = 0;
            return input;
        }
        let changed = self.candidate ^ id;
        if changed & SHAPE != 0 {
            self.since = ms;
        }
        if changed & MODE != 0 || self.candidate == 0 {
            self.tilt_since = ms;
            // A brief false thumb/finger reading while tilting should not
            // transpose the chord. Deliberate new shapes remain playable.
            if id != 0 && (id ^ self.current) & MODE != 0 {
                self.guard_until = ms.saturating_add(110);
            }
        }
        self.candidate = id;
        if id == 0 {
            if ms.saturating_sub(self.since) >= 85 {
                self.current = 0;
            }
            return self.current;
        }
        // Do not restart the tilt timer on an unstable finger observation.
        if ms.saturating_sub(self.tilt_since) >= 55 {
            self.current = (self.current & !MODE) | (input & MODE);
        }
        if ms >= self.guard_until && ms.saturating_sub(self.since) >= 50 {
            self.current = (self.current & !SHAPE) | (input & SHAPE);
        }
        self.current = (self.current & ID_MASK) | (input & !ID_MASK);
        self.current
    }
}
pub fn notes(cmd: u32) -> [u32; 4] {
    let k = (cmd >> 9 & 15) % 12;
    let root = if k >= 4 { 48 } else { 60 } + k + [0, 0, 2, 4, 5, 7, 9, 0][(cmd & 7) as usize]
        - (cmd & 7 == 7) as u32
        + (cmd >> 8 & 1)
        - 12 * (cmd >> 7 & 1)
        - (cmd >> 16 & 1);
    let m = cmd >> 3 & 1;
    let t = 4 - m;
    match cmd >> 4 & 7 {
        2 => [t, 7, 12, 12 + t],
        3 => [0, t, 7, 11 - m],
        4 => [0, t, 7 - m, 10 - m],
        _ => [0, 7, 12, 12 + t],
    }
    .map(|x| x + root)
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn voicings() {
        for (id, expect) in [
            (17, [60, 67, 72, 76]),
            (33, [64, 67, 72, 76]),
            (49, [60, 64, 67, 71]),
            (65, [60, 64, 67, 70]),
            (25, [60, 67, 72, 75]),
            (41, [63, 67, 72, 75]),
            (57, [60, 63, 67, 70]),
            (73, [60, 63, 66, 69]),
        ] {
            assert_eq!(notes(id), expect);
        }
    }
    #[test]
    fn keys_and_register() {
        for k in 0..12 {
            assert_eq!(notes(17 | k << 9)[0], if k < 4 { 60 + k } else { 48 + k });
        }
        assert_eq!(notes(23)[0], 59);
        assert_eq!(notes(17 | 128 | 256)[0], 49);
    }
    #[test]
    fn debounce() {
        let mut g = Gate::default();
        for (t, c, expected) in [
            (0, 17, 17),
            (12, 18, 17),
            (33, 17, 17),
            (60, 0, 17),
            (110, 17, 17),
            (150, 0, 17),
            (235, 0, 0),
        ] {
            assert_eq!(g.update(c, t), expected);
        }
    }
}
