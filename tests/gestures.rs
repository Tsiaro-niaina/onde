use onde::music::*;

// Mirror a palm and rotate in camera pixels, then normalize as MediaPipe does.
fn pose(mask: u32, angle: f32, right: bool, aspect: f32, height: f32) -> Hand {
    let mut h = [0.; 42];
    let (sin, cos) = angle.to_radians().sin_cos();
    let side = if right { -1. } else { 1. };
    let mut put = |id: usize, x: f32, y: f32| {
        h[2 * id] = 0.5 + side * (0.2 + (x * cos - y * sin) / aspect);
        h[2 * id + 1] = height + x * sin + y * cos;
    };
    put(0, 0., 0.);
    put(1, -0.04, -0.06);
    put(2, -0.07, -0.10);
    if mask & 16 != 0 {
        put(3, -0.11, -0.13);
        put(4, -0.16, -0.14);
    } else {
        put(3, -0.05, -0.1);
        put(4, -0.02, -0.13);
    }
    for (idx, x) in [-0.05, 0., 0.045, 0.09].into_iter().enumerate() {
        let base = 5 + 4 * idx;
        put(base, x, -0.19);
        put(base + 1, x, -0.25);
        put(base + 2, x, -0.24);
        put(
            base + 3,
            x,
            if mask & (1 << idx) != 0 { -0.34 } else { -0.14 },
        );
    }
    h
}

#[test]
fn tilt_keeps_fingers_for_both_hands() {
    for aspect in [1.0, 4. / 3., 16. / 9.] {
        for (mask, d) in [(1, 1), (3, 2), (7, 3), (15, 4), (31, 5), (9, 6), (25, 7)] {
            for swap in [false, true] {
                for angle in [-42., -12., 18., 48.] {
                    let a = pose(mask, angle, swap, aspect, 0.61);
                    let b = pose(1, 0., !swap, aspect, 0.6);
                    let hands = if swap { [b, a] } else { [a, b] };
                    let raw = Interpreter::default().frame(&hands, swap, 9, 0, 1000, aspect, 0);
                    assert_eq!(raw as u32 & 511, 16 + d + 8 * (angle > 0.) as u32);
                    assert_eq!((raw >> 32) & 31, mask as u64);
                }
            }
        }
    }
}

#[test]
fn a_major_minor_and_back() {
    let mut g = Interpreter::default();
    for (t, angle, third) in [
        (0, -20., 73),
        (66, 28., 73),
        (132, 27., 72),
        (198, 0., 72),
        (264, -25., 72),
        (330, -20., 73),
    ] {
        let pair = [pose(1, angle, false, 1., 0.65), pose(1, 0., true, 1., 0.65)];
        let c = g.frame(&pair, false, 9, 0, t, 1., 0) as u32;
        assert_eq!(notes(c), [57, 64, 69, third]);
    }
}
#[test]
fn a_inversion_and_minor_at_low_frame_rates() {
    for period in [40, 50, 67, 100] {
        let mut player = Interpreter::default();
        let aspect = 4. / 3.;
        for (frame, (angle, fingers, expected)) in [
            (-20., 1, [57, 64, 69, 73]),
            (-20., 3, [61, 64, 69, 73]),
            (28., 3, [60, 64, 69, 72]),
            (28., 1, [57, 64, 69, 72]),
            (-20., 1, [57, 64, 69, 73]),
        ]
        .into_iter()
        .enumerate()
        {
            let pair = [
                pose(1, angle, false, aspect, 0.65),
                pose(fingers, 0., true, aspect, 0.65),
            ];
            for sample in 0..4 {
                let ms = (frame as u64 * 4 + sample) * period;
                let cmd = player.frame(&pair, false, 9, 0, ms, aspect, 0) as u32;
                assert_eq!(cmd & 7, 1);
                if sample >= 2 || frame == 0 {
                    assert_eq!(notes(cmd), expected, "frame={frame} period={period}");
                }
            }
        }
    }
}
#[test]
fn transposition_is_optional_and_thumb_is_independent() {
    for (height, setting, offset) in [
        (0.40, 0, 0),
        (0.40, 1, 1),
        (0.61, 3, 0),
        (0.83, 1, 0),
        (0.83, 2, -1),
    ] {
        for (mask, octave) in [(1, 0), (17, -12)] {
            let pair = [
                pose(1, 27., false, 1., height),
                pose(mask, -24., true, 1., 0.6),
            ];
            let cmd = Interpreter::default().frame(&pair, false, 9, 0, 12, 1., setting) as u32;
            assert_eq!(notes(cmd)[0] as i32, 57 + offset + octave);
            assert_eq!(cmd & 0x7f, 25);
        }
    }
}
#[test]
fn reject_missing_hand_and_stale_state() {
    let mut g = Interpreter::default();
    let l = pose(1, 25., false, 1., 0.65);
    let r = pose(1, 0., true, 1., 0.65);
    let left_alone = g.frame(&[l, [0.; 42]], false, 9, 0, 0, 1., 0);
    assert_eq!(left_alone as u32, 0);
    assert_eq!((left_alone >> 32) & 0x7f, 97);
    assert_ne!(g.frame(&[l, r], false, 9, 0, 100, 1., 0) as u32, 0);
    assert_eq!(g.frame(&[l, [0.; 42]], false, 9, 0, 1000, 1., 0) as u32, 0);
}

// Reference pitches in Hz as presented by the deployed web instrument.
// Enumerate every key, degree, voicing, octave and optional semitone shift.
#[test]
fn web_pitches() {
    let roots = [
        261.63,
        277.18,
        293.66,
        311.13,
        329.63 / 2.,
        349.23 / 2.,
        369.99 / 2.,
        392. / 2.,
        415.30 / 2.,
        220.,
        233.08,
        246.94,
    ];
    let intervals = [
        [0, 7, 12, 16],
        [4, 7, 12, 16],
        [0, 4, 7, 11],
        [0, 4, 7, 10],
        [0, 7, 12, 15],
        [3, 7, 12, 15],
        [0, 3, 7, 10],
        [0, 3, 6, 9],
    ];
    for (k, root) in roots.iter().enumerate() {
        for (degree, base) in [0, 2, 4, 5, 7, 9, -1].into_iter().enumerate() {
            for (v, chord) in intervals.iter().enumerate() {
                for (shift, bits) in [(0, 0), (1, 256), (-1, 65536)] {
                    for (octave, thumb) in [(0, 0), (-12, 128)] {
                        let cmd = (k << 9)
                            | (degree + 1)
                            | ((v % 4 + 1) << 4)
                            | ((v / 4) << 3)
                            | bits
                            | thumb;
                        for (midi, interval) in notes(cmd as u32).iter().zip(chord) {
                            let expected =
                                root * 2f64.powf(f64::from(base + interval + shift + octave) / 12.);
                            let actual = 440. * 2f64.powf((f64::from(*midi) - 69.) / 12.);
                            assert!((actual / expected - 1.).abs() < 0.00003);
                        }
                    }
                }
            }
        }
    }
}

// A curled middle finger can protrude beyond the midpoint of its first
// phalanx even though its tip has turned back toward the palm.
#[test]
fn curled_middle_does_not_trigger_first_inversion() {
    for swap in [false, true] {
        for angle in [-32f32, 0., 32.] {
            let aspect = 4. / 3.;
            let mut b = pose(1, angle, !swap, aspect, 0.62);
            let a = pose(1, angle, swap, aspect, 0.62);
            let (sin, cos) = angle.to_radians().sin_cos();
            let side = if swap { 1. } else { -1. };
            b[24] = b[0] + side * 0.244 * sin / aspect;
            b[25] = b[1] - 0.244 * cos;
            let mut g = Interpreter::default();
            for (t, expr, want) in [
                (0, b, 1),
                (50, pose(3, angle, !swap, aspect, 0.62), 1),
                (100, pose(3, angle, !swap, aspect, 0.62), 2),
                (150, b, 2),
                (200, b, 1),
            ] {
                let pair = if swap { [expr, a] } else { [a, expr] };
                let cmd = g.frame(&pair, swap, 9, 0, t, aspect, 0) as u32;
                assert_eq!((cmd >> 4) & 7, want, "angle={angle} t={t}");
                assert_eq!(cmd & 7, 1);
            }
        }
    }
}

#[test]
fn tilt_does_not_change_degree_when_a_finger_flickers() {
    for voice in [16, 32] {
        let mut g = Gate::default();
        for (ms, raw, stable) in [
            (0, 1, 1),
            (45, 10, 1),
            (95, 10, 1),
            (145, 9, 9),
            (210, 9, 9),
            (260, 1, 9),
            (310, 1, 9),
            (360, 1, 1),
            (420, 2, 1),
            (480, 2, 2),
        ] {
            assert_eq!(g.update(raw | voice, ms), stable | voice, "ms={ms}");
        }
    }
}
#[test]
fn small_wrist_jitter_does_not_toggle_mode() {
    let mut g = Interpreter::default();
    for (i, (angle, minor)) in [
        (-15., false),
        (3., false),
        (4., false),
        (22., false),
        (22., true),
        (-2., true),
        (1., true),
        (-20., true),
        (-20., false),
    ]
    .into_iter()
    .enumerate()
    {
        let pair = [pose(1, angle, false, 1., 0.65), pose(1, 0., true, 1., 0.65)];
        let command = g.frame(&pair, false, 9, 0, i as u64 * 65, 1., 0) as u32;
        assert_eq!(command & 15, if minor { 9 } else { 1 });
    }
}

#[test]
fn inclined_thumb_pointing_up_does_not_raise_the_degree() {
    for swap in [false, true] {
        for aspect in [4. / 3., 16. / 9.] {
            let mut g = Interpreter::default();
            for (step, (angle, thumb, wanted)) in [
                (-20., false, 1),
                (35., false, 9),
                (35., true, 10),
                (35., false, 9),
                (-20., false, 1),
            ]
            .into_iter()
            .enumerate()
            {
                let mut chord = pose(if thumb { 17 } else { 1 }, angle, swap, aspect, 0.65);
                if angle > 0. && !thumb {
                    // Thumb is against the index. Its tip moves up and slightly
                    // back in the image, yet clears the rotating palm axis.
                    let side = if swap { -1. } else { 1. };
                    let (s, c) = angle.to_radians().sin_cos();
                    for (i, x, y) in [(3, -0.082, -0.13), (4, -0.10, -0.175)] {
                        chord[2 * i] = chord[0] + side * (x * c - y * s) / aspect;
                        chord[2 * i + 1] = chord[1] + x * s + y * c;
                    }
                    assert!((chord[8] - chord[6]) * side > 0.);
                }
                let expr = pose(17, 0., !swap, aspect, 0.65);
                let hands = if swap { [expr, chord] } else { [chord, expr] };
                for frame in 0..4 {
                    let out = g.frame(
                        &hands,
                        swap,
                        9,
                        0,
                        (4 * step as u64 + frame) * 65,
                        aspect,
                        0,
                    );
                    assert_ne!(out & 128, 0, "octave");
                    assert_eq!((out >> 51) & 1, u64::from(angle > 0. && !thumb));
                    if frame == 3 {
                        assert_eq!(out & 15, wanted, "step {step}, swap={swap}");
                        assert_eq!((out >> 48) & 7, wanted & 7);
                    }
                }
            }
        }
    }
}
