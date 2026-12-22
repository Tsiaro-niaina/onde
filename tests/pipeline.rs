use onde::{music::*, synth::Synth};
fn hand(mask: u32) -> Hand {
    let mut h = [0.5; 42];
    h[1] = 0.7;
    h[10] = 0.45;
    h[34] = 0.56;
    h[6] = 0.46;
    for i in 0..4 {
        if mask & (1 << i) != 0 {
            h[17 + 8 * i] = 0.2;
        }
    }
    h
}
#[test]
fn mapping() {
    for (mask, thumb, d) in [
        (0, false, 0),
        (1, false, 1),
        (3, false, 2),
        (7, false, 3),
        (15, false, 4),
        (15, true, 5),
        (9, false, 6),
        (9, true, 7),
    ] {
        let mut l = hand(mask);
        if thumb {
            l[8] = 0.1;
        }
        assert_eq!(classify(&l, &hand(1), false, 0, 0) & 7, d);
    }
    // Rotated and mirrored poses are exercised in gestures.rs.
    assert_eq!(classify(&hand(1), &hand(0), false, 0, 0), 0);
}
#[test]
fn signal_and_release() {
    for patch in 0..5 {
        let cmd = classify(&hand(1), &hand(1), false, 0, patch);
        let mut s = Synth::default();
        let mut block = [0; 192];
        for _ in 0..100 {
            s.render(cmd, 48000., &mut block);
        }
        assert!(block.iter().any(|x| x.unsigned_abs() > 200));
        for _ in 0..100 {
            s.render(0, 48000., &mut block);
        }
        assert_eq!(block, [0; 192]);
    }
}

#[test]
fn slow_camera_attack_and_recovery() {
    let mut g = Gate::default();
    let a = classify(&hand(1), &hand(1), false, 0, 0);
    let b = classify(&hand(3), &hand(1), false, 0, 0);
    assert_eq!(g.update(a, 125), a);
    assert_eq!(g.update(0, 250), a);
    assert_eq!(g.update(a, 375), a);
    assert_eq!(g.update(b, 500), a);
    assert_eq!(g.update(b, 625), b);
    assert_eq!(g.update(0, 750), b);
    assert_eq!(g.update(0, 875), 0);
    assert_eq!(g.update(a, 1000), a);
}

#[test]
fn silent_blocks_are_overwritten_and_can_restart() {
    let mut s = Synth::default();
    let mut b = [42; 192];
    s.render(0, 44100., &mut b);
    assert_eq!(b, [0; 192]);
    let cmd = classify(&hand(1), &hand(3), false, 6, 2);
    for _ in 0..2 {
        s.render(cmd, 44100., &mut b);
        assert!(b.iter().any(|&v| v != 0));
        for _ in 0..100 {
            s.render(0, 44100., &mut b);
        }
        assert_eq!(b, [0; 192]);
    }
}

#[test]
fn output_is_invariant_to_audio_block_size() {
    for patch in 0..5 {
        let cmd = classify(&hand(7), &hand(15), false, 4, patch);
        let mut grouped = Synth::default();
        let mut split = Synth::default();
        let mut a = [0; 1536];
        let mut b = [0; 1536];
        grouped.render(cmd, 48000., &mut a);
        for block in b.chunks_mut(192) {
            split.render(cmd, 48000., block);
        }
        assert_eq!(a, b);
    }
}
