// Camera x is unmirrored. Work in units of image height, so a rotation of
// the palm does not change the classification on a wide camera.
use crate::music::Hand;

#[derive(Clone, Copy)]
struct Point(f32, f32);
impl Point {
    fn minus(self, r: Self) -> Self {
        Self(self.0 - r.0, self.1 - r.1)
    }
    fn dot(self, r: Self) -> f32 {
        self.0 * r.0 + self.1 * r.1
    }
}

pub struct Pose {
    pub mask: u32, // index, middle, ring, pinky, thumb
    pub minor: bool,
    pub bottom: f32,
    pub valid: bool,
}

impl Pose {
    pub fn read(h: &Hand, aspect: f32, right: bool, previous: u32) -> Self {
        let invalid = Self {
            mask: 0,
            minor: false,
            bottom: 0.,
            valid: false,
        };
        if !h.iter().all(|v| v.is_finite()) {
            return invalid;
        }
        let p = |i: usize| Point(h[2 * i] * aspect, h[2 * i + 1]);
        let palm = p(9).minus(p(0));
        let scale = palm.dot(palm);
        if scale < 0.000025 {
            return invalid;
        }
        let mut mask = 0;
        for (i, base) in [5, 9, 13, 17].into_iter().enumerate() {
            let tip = p(base + 3);
            let phalanx = p(base + 1).minus(p(base));
            // Measure past the PIP, not halfway along the first phalanx.
            // A curled finger can clear that midpoint but points back toward
            // the palm. Test both the hand axis and the finger's own direction.
            let distal = tip.minus(p(base + 1));
            let held = previous & (1 << i) != 0;
            let margin = if held { 0.035 } else { 0.09 };
            let aligned = distal.dot(phalanx) >= 0.;
            if aligned && distal.dot(palm) > margin * scale {
                mask |= 1 << i;
            }
        }
        // A thumb resting across the palm must not select a new degree
        // or octave when the whole hand rotates.
        let mut lateral = Point(-palm.1, palm.0);
        if p(5).minus(p(17)).dot(lateral) < 0. {
            lateral = Point(-lateral.0, -lateral.1);
        }
        let spread = p(4).minus(p(5)).dot(lateral);
        let open = previous & 16 != 0;
        if spread > scale * if open { 0.09 } else { 0.16 }
            && p(4).minus(p(2)).dot(lateral) > scale * 0.04
            && p(4).minus(p(3)).dot(lateral) > 0.
        {
            mask |= 16;
        }
        // The wrist must be closer to the screen centre than both knuckles.
        // Use a narrow dead band to prevent rapid swaps at the boundary.
        let dir = if right { -1. } else { 1. };
        let edge = (dir * palm.0).min(dir * p(13).minus(p(0)).0);
        let minor = if previous & 32 != 0 {
            edge >= 0. || edge * edge < 0.0064 * scale
        } else {
            edge > 0. && edge * edge > 0.01 * scale
        };
        let bottom = h.iter().skip(1).step_by(2).copied().fold(0f32, f32::max);
        Self {
            mask,
            minor,
            bottom,
            valid: true,
        }
    }
    // For the chord hand the thumb tip must also clear the MCP and IP
    // horizontally in the upright camera image. A thumb held against an
    // inclined index can pass the palm-relative spread test by itself.
    // Return whether this extra check rejected a candidate for telemetry.
    pub fn filter_chord_thumb(&mut self, h: &Hand) -> bool {
        if self.mask & 16 == 0 {
            return false;
        }
        // Signed area gives the direction from pinky to index, even for
        // the back of the hand. The aspect ratio cancels in the sign.
        let side = (h[10] - h[34]) * (h[1] - h[19]) + (h[11] - h[35]) * (h[18] - h[0]);
        let open = if side < 0. {
            h[8] < h[4].min(h[6])
        } else {
            h[8] > h[4].max(h[6])
        };
        if !open {
            self.mask &= !16;
        }
        !open
    }
    pub fn degree(&self) -> u32 {
        if self.mask & 15 == 9 {
            6 + (self.mask >> 4)
        } else {
            self.mask.count_ones()
        }
    }
    pub fn bits(&self) -> u32 {
        self.mask | ((self.minor as u32) << 5) | ((self.valid as u32) << 6)
    }
}
