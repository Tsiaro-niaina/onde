use crate::music::notes;
#[repr(C)]
#[derive(Default)]
pub struct Synth {
    phase: [f32; 8],
    step: [f32; 8],
    last: u32,
    gain: f32,
    cut: f32,
    lp: f32,
    out: f32,
}
fn blep(p: f32, d: f32) -> f32 {
    if p < d {
        let t = p / d;
        2. * t - t * t - 1.
    } else if p > 1. - d {
        let t = (p - 1.) / d;
        t * t + 2. * t + 1.
    } else {
        0.
    }
}
#[inline(always)]
fn wave(p: f32, d: f32, k: u32) -> f32 {
    let tri = 1. - 4. * (p - 0.5).abs();
    match k {
        1 | 3 => 2. * p - 1. - blep(p, d),
        2 => {
            (if p < 0.5 { 0.7 } else { -0.7 })
                + 0.7 * (blep(p, d) - blep(if p < 0.5 { p + 0.5 } else { p - 0.5 }, d))
        }
        4 => tri * (1.5 - 0.6 * tri * tri) + 0.19 * (2. * p - 1. - blep(p, d)),
        _ => tri,
    }
}
impl Synth {
    pub fn render(&mut self, cmd: u32, rate: f32, buf: &mut [i16]) {
        // Keep feeding AudioTrack in silence but stop the oscillators and
        // filters once the release is below one PCM unit, before denormals.
        if cmd == 0 && self.gain < 0.01 && self.lp.abs() < 0.1 && self.out.abs() < 0.1 {
            self.lp = 0.;
            self.out = 0.;
            self.gain = 0.;
            buf.fill(0);
            return;
        }
        let id = cmd & crate::music::ID_MASK;
        if id != 0 && id != self.last {
            self.last = id;
            for (i, n) in notes(cmd).iter().enumerate() {
                let mut step = 32.703196 / rate;
                for _ in 24..*n {
                    step *= 1.0594631
                }
                self.step[i] = step;
                self.step[i + 4] = step * 1.004;
            }
        }
        let patch = (self.last >> 13) & 7;
        let goal = (cmd >> 16 & 254) as f32 * 29.;
        let t = (cmd >> 24) as f32 / 127. - 1.;
        let hz = 1200. + t * if t < 0. { 950. } else { 3800. };
        let cutoff = 6.2831855 * hz / (rate + 6.2831855 * hz);
        let speed = if goal < self.gain {
            75.
        } else {
            [240., 270., 250., 15., 43.][patch.min(4) as usize]
        } / rate;
        match patch {
            1 => self.block::<1>(buf, goal, speed, cutoff, rate),
            2 => self.block::<2>(buf, goal, speed, cutoff, rate),
            3 => self.block::<3>(buf, goal, speed, cutoff, rate),
            4 => self.block::<4>(buf, goal, speed, cutoff, rate),
            _ => self.block::<0>(buf, goal, speed, cutoff, rate),
        }
    }
    fn block<const PATCH: u32>(
        &mut self,
        buf: &mut [i16],
        goal: f32,
        speed: f32,
        cutoff: f32,
        rate: f32,
    ) {
        for x in buf {
            self.gain += (goal - self.gain) * speed;
            self.cut += (cutoff - self.cut) * (40. / rate);
            let mut y = 0.;
            for i in 0..if PATCH == 3 { 8 } else { 4 } {
                let p = &mut self.phase[i];
                let d = self.step[i];
                *p += d;
                if *p >= 1. {
                    *p -= 1.
                }
                y += wave(*p, d, PATCH);
            }
            if PATCH == 3 {
                y *= 0.5
            }
            self.lp += (y * self.gain - self.lp) * self.cut;
            self.out += (self.lp - self.out) * self.cut;
            *x = self.out as i16;
        }
    }
}
