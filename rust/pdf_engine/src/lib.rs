pub mod image_proc;
pub mod layout;
pub mod models;
pub mod pdf_writer;
pub mod pipeline;

#[cfg(target_os = "android")]
pub mod android_jni;

#[cfg(test)]
mod tests {
    use std::path::PathBuf;

    use image::{ImageBuffer, Rgba};
    use lopdf::Document;
    use tempfile::tempdir;

    use crate::layout::calculate_placement;
    use crate::models::{
        PageInput, PageMargin, PageOrientation, PageSizePreset, PdfRequest, QualityPreset,
    };
    use crate::pipeline::generate_pdf;

    #[test]
    fn layout_fit_image_preserves_aspect_ratio_and_zero_margins() {
        let p = calculate_placement(
            1200,
            600,
            PageSizePreset::FitImage,
            PageOrientation::Portrait,
            PageMargin::Normal,
        );
        assert!((p.page_w_pt - 595.0).abs() < 0.01);
        assert!((p.page_h_pt - 297.5).abs() < 0.01);
        assert!((p.draw_w - p.page_w_pt).abs() < 0.01);
        assert!((p.draw_h - p.page_h_pt).abs() < 0.01);
        assert!((p.draw_x - 0.0).abs() < 0.01);
        assert!((p.draw_y - 0.0).abs() < 0.01);
    }

    #[test]
    fn layout_a4_auto_switches_to_landscape_for_wide_image() {
        let p = calculate_placement(
            1920,
            1080,
            PageSizePreset::A4,
            PageOrientation::Auto,
            PageMargin::Small,
        );
        assert!((p.page_w_pt - 842.0).abs() < 0.01);
        assert!((p.page_h_pt - 595.0).abs() < 0.01);
        assert!(p.draw_x >= 18.0 - 0.01);
        assert!(p.draw_y >= 18.0 - 0.01);
        let ratio = p.draw_w / p.draw_h;
        assert!((ratio - (1920.0 / 1080.0)).abs() < 0.01);
    }

    #[test]
    fn layout_letter_portrait_respects_normal_margin() {
        let p = calculate_placement(
            1000,
            1000,
            PageSizePreset::Letter,
            PageOrientation::Portrait,
            PageMargin::Normal,
        );
        assert!((p.page_w_pt - 612.0).abs() < 0.01);
        assert!((p.page_h_pt - 792.0).abs() < 0.01);
        assert!((p.draw_w - (612.0 - 72.0)).abs() < 0.01);
        assert!((p.draw_h - p.draw_w).abs() < 0.01);
    }

    fn write_test_png(path: &PathBuf, w: u32, h: u32, transparent_corners: bool) {
        let mut img = ImageBuffer::<Rgba<u8>, Vec<u8>>::new(w, h);
        for (x, y, px) in img.enumerate_pixels_mut() {
            if transparent_corners && x < 10 && y < 10 {
                *px = Rgba([0, 0, 0, 0]);
            } else {
                *px = Rgba([198, 61, 47, 255]);
            }
        }
        img.save(path).expect("save png");
    }

    #[test]
    fn generate_multipage_pdf_original_flate_and_validate_with_lopdf() {
        let dir = tempdir().unwrap();
        let png1 = dir.path().join("page1.png");
        let png2 = dir.path().join("page2.png");
        let pdf_out = dir.path().join("out_original.pdf");

        write_test_png(&png1, 120, 80, true);
        write_test_png(&png2, 80, 160, false);

        let req = PdfRequest {
            pages: vec![
                PageInput {
                    path: png1.to_string_lossy().to_string(),
                    rotation_degrees: 0,
                    display_name: "page1.png".to_string(),
                },
                PageInput {
                    path: png2.to_string_lossy().to_string(),
                    rotation_degrees: 90,
                    display_name: "page2.png".to_string(),
                },
            ],
            output_path: pdf_out.to_string_lossy().to_string(),
            page_size: PageSizePreset::A4,
            orientation: PageOrientation::Auto,
            margin: PageMargin::Small,
            quality: QualityPreset::Original,
        };

        let mut progress_calls = Vec::new();
        let mut logs = Vec::new();
        let res = generate_pdf(
            &req,
            &mut |c, t, name| progress_calls.push((c, t, name.to_string())),
            &mut |lvl, msg| logs.push((lvl.to_string(), msg.to_string())),
            &|| false,
        )
        .expect("PDF generation should succeed");

        assert_eq!(res.page_count, 2);
        assert!(res.output_bytes > 200);
        assert_eq!(progress_calls.len(), 2);
        assert!(!logs.is_empty());

        let doc = Document::load(&pdf_out).expect("lopdf should parse generated FlateDecode PDF");
        let pages = doc.get_pages();
        assert_eq!(pages.len(), 2);
    }

    #[test]
    fn generate_pdf_balanced_jpeg_and_compact_validate_with_lopdf() {
        let dir = tempdir().unwrap();
        let png1 = dir.path().join("scan.png");
        write_test_png(&png1, 400, 300, true);

        for quality in [QualityPreset::Balanced, QualityPreset::Compact] {
            let pdf_out = dir.path().join(format!("out_{:?}.pdf", quality));
            let req = PdfRequest {
                pages: vec![PageInput {
                    path: png1.to_string_lossy().to_string(),
                    rotation_degrees: 0,
                    display_name: "scan.png".to_string(),
                }],
                output_path: pdf_out.to_string_lossy().to_string(),
                page_size: PageSizePreset::FitImage,
                orientation: PageOrientation::Auto,
                margin: PageMargin::None,
                quality,
            };

            let res = generate_pdf(&req, &mut |_, _, _| {}, &mut |_, _| {}, &|| false)
                .expect("JPEG PDF should succeed");
            assert_eq!(res.page_count, 1);

            let doc = Document::load(&pdf_out).expect("lopdf should parse JPEG PDF");
            assert_eq!(doc.get_pages().len(), 1);
        }
    }

    #[test]
    fn cancellation_deletes_partial_output() {
        let dir = tempdir().unwrap();
        let png1 = dir.path().join("p1.png");
        write_test_png(&png1, 64, 64, false);
        let pdf_out = dir.path().join("cancelled.pdf");

        let req = PdfRequest {
            pages: vec![PageInput {
                path: png1.to_string_lossy().to_string(),
                rotation_degrees: 0,
                display_name: "p1.png".to_string(),
            }],
            output_path: pdf_out.to_string_lossy().to_string(),
            page_size: PageSizePreset::A4,
            orientation: PageOrientation::Auto,
            margin: PageMargin::None,
            quality: QualityPreset::Balanced,
        };

        let res = generate_pdf(&req, &mut |_, _, _| {}, &mut |_, _| {}, &|| true);
        assert!(res.is_err());
        assert!(!pdf_out.exists(), "partial PDF file must be removed on cancel");
    }
}
