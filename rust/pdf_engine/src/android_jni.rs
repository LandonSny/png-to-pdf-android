use jni::objects::{JClass, JObject, JString, JValue};
use jni::sys::{jint, jstring};
use jni::JNIEnv;

use crate::models::{NativeResponse, PdfRequest};
use crate::pipeline::generate_pdf;

#[no_mangle]
pub extern "system" fn Java_com_localpdf_png2pdf_rust_RustPdfBridge_nativeEngineVersion(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    let ver = format!("pdf_engine v{}", env!("CARGO_PKG_VERSION"));
    env.new_string(ver)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_localpdf_png2pdf_rust_RustPdfBridge_nativeGeneratePdf<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    request_json: JString<'local>,
    callback: JObject<'local>,
) -> jstring {
    let json_str: String = match env.get_string(&request_json) {
        Ok(s) => s.into(),
        Err(e) => {
            return make_error_json(&mut env, format!("Invalid request JNI string: {}", e));
        }
    };

    let req: PdfRequest = match serde_json::from_str(&json_str) {
        Ok(r) => r,
        Err(e) => {
            return make_error_json(&mut env, format!("Invalid request JSON: {}", e));
        }
    };

    let has_callback = !callback.is_null();
    let res = generate_pdf_with_jni(&mut env, &req, &callback, has_callback);

    let response = match res {
        Ok(result) => NativeResponse {
            ok: true,
            result: Some(result),
            error: None,
        },
        Err(err) => NativeResponse {
            ok: false,
            result: None,
            error: Some(err),
        },
    };

    let out_json = serde_json::to_string(&response)
        .unwrap_or_else(|e| format!("{{\"ok\":false,\"error\":\"Serialization error: {}\"}}", e));

    env.new_string(out_json)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

fn generate_pdf_with_jni<'local>(
    env: &mut JNIEnv<'local>,
    req: &PdfRequest,
    callback: &JObject<'local>,
    has_callback: bool,
) -> Result<crate::models::PdfResult, String> {
    use std::cell::RefCell;

    let env_cell = RefCell::new(env);

    let mut on_progress = |current: usize, total: usize, name: &str| {
        if !has_callback {
            return;
        }
        let mut env_ref = env_cell.borrow_mut();
        if let Ok(j_name) = env_ref.new_string(name) {
            let _ = env_ref.call_method(
                callback,
                "onProgress",
                "(IILjava/lang/String;)V",
                &[
                    JValue::Int(current as jint),
                    JValue::Int(total as jint),
                    JValue::Object(&j_name),
                ],
            );
            if env_ref.exception_check().unwrap_or(false) {
                let _ = env_ref.exception_clear();
            }
        }
    };

    let mut on_log = |level: &str, msg: &str| {
        if !has_callback {
            return;
        }
        let mut env_ref = env_cell.borrow_mut();
        if let (Ok(j_lvl), Ok(j_msg)) = (env_ref.new_string(level), env_ref.new_string(msg)) {
            let _ = env_ref.call_method(
                callback,
                "onLog",
                "(Ljava/lang/String;Ljava/lang/String;)V",
                &[JValue::Object(&j_lvl), JValue::Object(&j_msg)],
            );
            if env_ref.exception_check().unwrap_or(false) {
                let _ = env_ref.exception_clear();
            }
        }
    };

    let is_cancelled = || -> bool {
        if !has_callback {
            return false;
        }
        let mut env_ref = env_cell.borrow_mut();
        let res = env_ref.call_method(callback, "isCancelled", "()Z", &[]);
        if env_ref.exception_check().unwrap_or(false) {
            let _ = env_ref.exception_clear();
            return false;
        }
        res.ok().and_then(|v| v.z().ok()).unwrap_or(false)
    };

    generate_pdf(req, &mut on_progress, &mut on_log, &is_cancelled)
}

fn make_error_json(env: &mut JNIEnv, err: String) -> jstring {
    let response = NativeResponse {
        ok: false,
        result: None,
        error: Some(err),
    };
    let out = serde_json::to_string(&response)
        .unwrap_or_else(|_| "{\"ok\":false,\"error\":\"Fatal JNI error\"}".to_string());
    env.new_string(out)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}
