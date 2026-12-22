use crate::{music::*, synth::Synth};
use core::ffi::c_void;
type Obj = *mut c_void;
type Env = *const *const usize;
// JNI function table slots defined by the JNI specification.
unsafe fn buffer<T>(e: Env, b: Obj, len: usize) -> *mut T {
    let addr: unsafe extern "system" fn(Env, Obj) -> Obj = core::mem::transmute(*(*e).add(230));
    let cap: unsafe extern "system" fn(Env, Obj) -> i64 = core::mem::transmute(*(*e).add(231));
    assert!(cap(e, b) >= (len * core::mem::size_of::<T>()) as i64);
    let p = addr(e, b).cast::<T>();
    assert!(!p.is_null() && p.is_aligned());
    p
}
// State buffers are zero-filled, aligned and confined to their owner thread.
#[no_mangle]
unsafe extern "system" fn Java_fr_onde_Main_gesture(
    e: Env,
    _: Obj,
    state: Obj,
    h: Obj,
    swap: u8,
    k: u32,
    p: u32,
    time: u64,
    aspect: f32,
    shift: u32,
) -> u64 {
    let hands = &*buffer::<[Hand; 2]>(e, h, 1);
    (*buffer::<Interpreter>(e, state, 1)).frame(hands, swap != 0, k, p, time, aspect, shift)
}
#[no_mangle]
unsafe extern "system" fn Java_fr_onde_Main_render(
    e: Env,
    _: Obj,
    s: Obj,
    b: Obj,
    n: u32,
    rate: u32,
    c: u32,
) {
    let out = core::slice::from_raw_parts_mut(buffer::<i16>(e, b, n as usize), n as usize);
    (*buffer::<Synth>(e, s, 1)).render(c, rate as f32, out)
}
#[no_mangle]
unsafe extern "system" fn Java_fr_onde_Main_convert(
    e: Env,
    _: Obj,
    y: Obj,
    u: Obj,
    v: Obj,
    out: Obj,
    w: u32,
    h: u32,
    ys: u32,
    cs: u32,
    stride: u32,
    rot: i32,
) {
    let (w, h, ys, cs, stride) = (
        w as usize,
        h as usize,
        ys as usize,
        cs as usize,
        stride as usize,
    );
    let l = buffer::<u8>(e, y, (h - 1) * ys + w);
    let size = (h / 2 - 1) * cs + (w / 2 - 1) * stride + 1;
    let a = buffer::<u8>(e, u, size);
    let b = buffer::<u8>(e, v, size);
    let dest = buffer::<u32>(e, out, w * h);
    for j in 0..h {
        for i in 0..w {
            let idx = j / 2 * cs + i / 2 * stride;
            let lum = 298 * (*l.add(j * ys + i) as i32 - 16);
            let cb = *a.add(idx) as i32 - 128;
            let cr = *b.add(idx) as i32 - 128;
            let channel = |z: i32| ((lum + z + 128) >> 8).clamp(0, 255) as u32;
            let pos = match rot {
                90 => i * h + h - 1 - j,
                180 => w * h - 1 - j * w - i,
                270 => (w - 1 - i) * h + j,
                _ => j * w + i,
            };
            *dest.add(pos) = 0xff000000
                | channel(409 * cr)
                | channel(-100 * cb - 208 * cr) << 8
                | channel(516 * cb) << 16;
        }
    }
}

// no_std, panic=abort. No unwinding across JNI.
#[cfg(target_os = "android")]
#[no_mangle]
pub extern "C" fn rust_eh_personality() {}
