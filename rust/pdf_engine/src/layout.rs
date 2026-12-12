use crate::models::{PageMargin, PageOrientation, PageSizePreset};

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct PagePlacement {
    pub page_w_pt: f64,
    pub page_h_pt: f64,
    pub draw_x: f64,
    pub draw_y: f64,
    pub draw_w: f64,
    pub draw_h: f64,
}

const A4_W_PT: f64 = 595.0;
const A4_H_PT: f64 = 842.0;
const LETTER_W_PT: f64 = 612.0;
const LETTER_H_PT: f64 = 792.0;

pub fn margin_points(margin: PageMargin) -> f64 {
    match margin {
        PageMargin::None => 0.0,
        PageMargin::Small => 18.0,
        PageMargin::Normal => 36.0,
    }
}

pub fn calculate_placement(
    img_w: u32,
    img_h: u32,
    size: PageSizePreset,
    orientation: PageOrientation,
    margin: PageMargin,
) -> PagePlacement {
    let w = img_w.max(1) as f64;
    let h = img_h.max(1) as f64;

    if size == PageSizePreset::FitImage {
        // Normalize width to 595 pt (standard A4 width) for predictable viewer zoom while keeping exact aspect ratio
        let scale = A4_W_PT / w;
        let page_w = A4_W_PT;
        let page_h = (h * scale).clamp(72.0, 14400.0);
        // Recompute draw rect if height was clamped so image is never distorted
        let eff_scale = (page_w / w).min(page_h / h);
        let draw_w = w * eff_scale;
        let draw_h = h * eff_scale;
        let draw_x = (page_w - draw_w) * 0.5;
        let draw_y = (page_h - draw_h) * 0.5;
        return PagePlacement {
            page_w_pt: page_w,
            page_h_pt: page_h,
            draw_x,
            draw_y,
            draw_w,
            draw_h,
        };
    }

    let (base_w, base_h) = match size {
        PageSizePreset::A4 => (A4_W_PT, A4_H_PT),
        PageSizePreset::Letter => (LETTER_W_PT, LETTER_H_PT),
        PageSizePreset::FitImage => unreachable!(),
    };

    let use_landscape = match orientation {
        PageOrientation::Auto => w > h,
        PageOrientation::Portrait => false,
        PageOrientation::Landscape => true,
    };

    let (page_w, page_h) = if use_landscape {
        (base_h, base_w)
    } else {
        (base_w, base_h)
    };

    let m = margin_points(margin);
    let avail_w = (page_w - 2.0 * m).max(1.0);
    let avail_h = (page_h - 2.0 * m).max(1.0);

    let scale = (avail_w / w).min(avail_h / h);
    let draw_w = w * scale;
    let draw_h = h * scale;
    let draw_x = (page_w - draw_w) * 0.5;
    let draw_y = (page_h - draw_h) * 0.5;

    PagePlacement {
        page_w_pt: page_w,
        page_h_pt: page_h,
        draw_x,
        draw_y,
        draw_w,
        draw_h,
    }
}
