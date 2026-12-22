use onde::{music::*, synth::Synth};
use std::{hint::black_box, time::Instant};
fn main() {
    let mut h = [0.5; 42];
    h[1] = 0.7;
    h[17] = 0.1;
    for p in 0..5 {
        let mut s = Synth::default();
        let mut b = [0; 192];
        let time = Instant::now();
        for _ in 0..25000 {
            let c = classify(black_box(&h), &h, false, 0, p);
            s.render(c, 48000., black_box(&mut b));
            black_box(&b);
        }
        println!(
            "patch {p} · {:.2} µs/bloc de 4 ms",
            time.elapsed().as_secs_f64() * 40.
        );
    }
}
