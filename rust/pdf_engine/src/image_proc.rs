use std::io::Write;
use std::path::Path;

use flate2::write::ZlibEncoder;
use flate2::Compression;
use image::codecs::jpeg::JpegEncoder;
use image::imageops::FilterType;
use image::{DynamicImage, ExtendedColorType};

use crate::models::QualityPreset;

#[derive(Debug, Clone)]
pub enum EncodedImage {
    FlateRgb {
        width: u32,
        height: u32,
        data: Vec<u8>,
    },
    Jpeg {
        width: u32,
        height: u32,
        data: Vec<u8>,
    },
}

impl EncodedImage {
    pub fn width(&self) -> u32 {
        match self {
            EncodedImage::FlateRgb { width, .. } => *width,
            EncodedImage::Jpeg { width, .. } => *width,
        }
    }

    pub fn height(&self) -> u32 {
        match self {
            EncodedImage::FlateRgb { height, .. } => *height,
            EncodedImage::Jpeg { height, .. } => *height,
        }
    }
}

fn max_dimension(quality: QualityPreset) -> u32 {
    match quality {
        QualityPreset::Original => 4096,
        QualityPreset::Balanced => 2400,
        QualityPreset::Compact => 1600,
    }
}

fn apply_rotation(img: DynamicImage, rotation_degrees: i32) -> DynamicImage {
    let norm = ((rotation_degrees % 360) + 360) % 360;
    match norm {
        90 => img.rotate90(),
        180 => img.rotate180(),
        270 => img.rotate270(),
        _ => img,
    }
}

/// Composites RGBA pixels onto an opaque white (#FFFFFF) background so transparent PNGs
/// never render with black backgrounds in PDF viewers.
fn flatten_to_rgb24(img: DynamicImage) -> (u32, u32, Vec<u8>) {
    let rgba = img.to_rgba8();
    let (w, h) = rgba.dimensions();
    let raw = rgba.into_raw();
    let mut rgb = Vec::with_capacity((w as usize) * (h as usize) * 3);

    for px in raw.chunks_exact(4) {
        let r = px[0] as u16;
        let g = px[1] as u16;
        let b = px[2] as u16;
        let a = px[3] as u16;

        if a == 255 {
            rgb.push(r as u8);
            rgb.push(g as u8);
            rgb.push(b as u8);
        } else if a == 0 {
            rgb.push(255);
            rgb.push(255);
            rgb.push(255);
        } else {
            let inv = 255 - a;
            rgb.push(((r * a + 255 * inv + 127) / 255) as u8);
            rgb.push(((g * a + 255 * inv + 127) / 255) as u8);
            rgb.push(((b * a + 255 * inv + 127) / 255) as u8);
        }
    }

    (w, h, rgb)
}

pub fn load_and_encode(
    path: &Path,
    rotation_degrees: i32,
    quality: QualityPreset,
) -> Result<(EncodedImage, bool), String> {
    let img = image::open(path)
        .map_err(|e| format!("Failed to decode image '{}': {}", path.display(), e))?;

    let rotated = apply_rotation(img, rotation_degrees);
    let max_dim = max_dimension(quality);
    let (cur_w, cur_h) = (rotated.width(), rotated.height());
    let mut was_resized = false;

    let sized = if cur_w > max_dim || cur_h > max_dim {
        was_resized = true;
        let filter = match quality {
            QualityPreset::Original => FilterType::Lanczos3,
            QualityPreset::Balanced => FilterType::Triangle,
            QualityPreset::Compact => FilterType::Triangle,
        };
        rotated.resize(max_dim, max_dim, filter)
    } else {
        rotated
    };

    let (w, h, rgb) = flatten_to_rgb24(sized);

    match quality {
        QualityPreset::Original => {
            let mut encoder = ZlibEncoder::new(Vec::new(), Compression::default());
            encoder
                .write_all(&rgb)
                .map_err(|e| format!("Zlib compression failed: {}", e))?;
            let compressed = encoder
                .finish()
                .map_err(|e| format!("Zlib finish failed: {}", e))?;
            Ok((
                EncodedImage::FlateRgb {
                    width: w,
                    height: h,
                    data: compressed,
                },
                was_resized,
            ))
        }
        QualityPreset::Balanced | QualityPreset::Compact => {
            let q = match quality {
                QualityPreset::Balanced => 85,
                QualityPreset::Compact => 65,
                QualityPreset::Original => unreachable!(),
            };
            let mut jpeg_buf = Vec::new();
            let mut encoder = JpegEncoder::new_with_quality(&mut jpeg_buf, q);
            encoder
                .encode(&rgb, w, h, ExtendedColorType::Rgb8)
                .map_err(|e| format!("JPEG encode failed: {}", e))?;
            Ok((
                EncodedImage::Jpeg {
                    width: w,
                    height: h,
                    data: jpeg_buf,
                },
                was_resized,
            ))
        }
    }
}
