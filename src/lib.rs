#![cfg_attr(target_os = "android", no_std)]
#[cfg(target_os = "android")]
#[panic_handler]
fn panic(_: &core::panic::PanicInfo) -> ! {
    unsafe { core::arch::asm!("brk 0", options(noreturn)) }
}
#[cfg(any(target_os = "android", feature = "host-jni"))]
mod bridge;
pub mod music;
pub mod pose;
pub mod synth;

// The standalone Android cdylib has no libc dependency. LLVM can emit
// memset even for safe Rust array initializers. Volatile stores prevent
// this implementation from being lowered to a recursive memset call.
#[cfg(target_os = "android")]
#[no_mangle]
unsafe extern "C" fn memset(
    dst: *mut core::ffi::c_void,
    value: i32,
    len: usize,
) -> *mut core::ffi::c_void {
    for i in 0..len {
        dst.cast::<u8>().add(i).write_volatile(value as u8);
    }
    dst
}
