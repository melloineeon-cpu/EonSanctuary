//! CPU trace slices for Perfetto. Always entered and left on the calling thread.
#![allow(unsafe_code)]

use std::ffi::{CStr, CString, c_char};
use std::marker::PhantomData;
use std::rc::Rc;

#[link(name = "android")]
unsafe extern "C" {
    fn ATrace_isEnabled() -> bool;
    fn ATrace_beginSection(name: *const c_char);
    fn ATrace_endSection();
}

pub struct Section {
    active: bool,
    _same_thread: PhantomData<Rc<()>>,
}

impl Section {
    pub fn new(name: &CStr) -> Self {
        let active = enabled();
        if active {
            // Android copies the NUL-terminated label during this call.
            unsafe { ATrace_beginSection(name.as_ptr()) };
        }
        Self { active, _same_thread: PhantomData }
    }
}

impl Drop for Section {
    fn drop(&mut self) {
        if self.active {
            unsafe { ATrace_endSection() };
        }
    }
}

pub fn enabled() -> bool {
    unsafe { ATrace_isEnabled() }
}

pub fn stamp_queue(
    prepared: u32,
    pending: usize,
    wet_held: usize,
    catching_up: bool,
    relaying: bool,
    limit: Option<&str>,
) {
    let label = CString::new(format!(
        "Eon stamp queue prepared={prepared} pending={pending} wet={wet_held} catch={} relay={} limit={}",
        u8::from(catching_up),
        u8::from(relaying),
        limit.unwrap_or("none"),
    )).expect("trace fields contain no NUL");
    let _mark = Section::new(&label);
}
