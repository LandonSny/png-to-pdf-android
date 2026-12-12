use std::path::Path;
use std::time::Instant;

use crate::image_proc::load_and_encode;
use crate::layout::calculate_placement;
use crate::models::{EngineLogEntry, PdfRequest, PdfResult};
use crate::pdf_writer::StreamingPdfWriter;

pub fn generate_pdf(
    req: &PdfRequest,
    on_progress: &mut dyn FnMut(usize, usize, &str),
    on_log: &mut dyn FnMut(&str, &str),
    is_cancelled: &dyn Fn() -> bool,
) -> Result<PdfResult, String> {
    if req.pages.is_empty() {
        return Err("No pages provided".to_string());
    }

    let started = Instant::now();
    let total = req.pages.len();
    let out_path = Path::new(&req.output_path);
    let mut logs = Vec::new();

    let mut emit_log = |level: &str, msg: String| {
        on_log(level, &msg);
        logs.push(EngineLogEntry {
            level: level.to_string(),
            message: msg,
        });
    };

    emit_log(
        "INFO",
        format!(
            "Starting PDF build: {} page(s), size={:?}, orient={:?}, margin={:?}, quality={:?}",
            total, req.page_size, req.orientation, req.margin, req.quality
        ),
    );

    let mut writer = StreamingPdfWriter::create(out_path)?;

    for (idx, page) in req.pages.iter().enumerate() {
        if is_cancelled() {
            emit_log("WARN", "PDF generation cancelled by user".to_string());
            drop(writer);
            let _ = std::fs::remove_file(out_path);
            return Err("Cancelled".to_string());
        }

        let current = idx + 1;
        on_progress(current, total, &page.display_name);

        let src_path = Path::new(&page.path);
        match load_and_encode(src_path, page.rotation_degrees, req.quality) {
            Ok((encoded, was_resized)) => {
                let placement = calculate_placement(
                    encoded.width(),
                    encoded.height(),
                    req.page_size,
                    req.orientation,
                    req.margin,
                );
                if let Err(err) = writer.add_page(&encoded, &placement) {
                    emit_log("ERROR", format!("Page {} write failed: {}", current, err));
                    drop(writer);
                    let _ = std::fs::remove_file(out_path);
                    return Err(err);
                }
                emit_log(
                    "INFO",
                    format!(
                        "Page {}/{} '{}' -> {}x{} px{}, page {:.1}x{:.1} pt",
                        current,
                        total,
                        page.display_name,
                        encoded.width(),
                        encoded.height(),
                        if was_resized { " (resized)" } else { "" },
                        placement.page_w_pt,
                        placement.page_h_pt
                    ),
                );
            }
            Err(err) => {
                emit_log(
                    "ERROR",
                    format!("Page {}/{} '{}' failed: {}", current, total, page.display_name, err),
                );
                drop(writer);
                let _ = std::fs::remove_file(out_path);
                return Err(err);
            }
        }
    }

    if is_cancelled() {
        emit_log("WARN", "PDF generation cancelled before finalize".to_string());
        drop(writer);
        let _ = std::fs::remove_file(out_path);
        return Err("Cancelled".to_string());
    }

    let output_bytes = match writer.finish() {
        Ok(bytes) => bytes,
        Err(err) => {
            emit_log("ERROR", format!("PDF finalize failed: {}", err));
            let _ = std::fs::remove_file(out_path);
            return Err(err);
        }
    };

    let elapsed_ms = started.elapsed().as_millis() as u64;
    emit_log(
        "INFO",
        format!(
            "PDF completed: {} bytes, {} page(s) in {} ms",
            output_bytes, total, elapsed_ms
        ),
    );

    Ok(PdfResult {
        output_path: req.output_path.clone(),
        page_count: total,
        output_bytes,
        elapsed_ms,
        logs,
    })
}
