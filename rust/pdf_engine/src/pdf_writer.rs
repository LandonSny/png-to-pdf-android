use std::fs::File;
use std::io::{BufWriter, Write};
use std::path::Path;

use crate::image_proc::EncodedImage;
use crate::layout::PagePlacement;

struct CountingWriter<W: Write> {
    inner: W,
    bytes_written: u64,
}

impl<W: Write> CountingWriter<W> {
    fn new(inner: W) -> Self {
        Self {
            inner,
            bytes_written: 0,
        }
    }

    fn write_bytes(&mut self, data: &[u8]) -> Result<(), String> {
        self.inner
            .write_all(data)
            .map_err(|e| format!("PDF write error: {}", e))?;
        self.bytes_written += data.len() as u64;
        Ok(())
    }

    fn write_str(&mut self, s: &str) -> Result<(), String> {
        self.write_bytes(s.as_bytes())
    }

    fn flush(&mut self) -> Result<(), String> {
        self.inner
            .flush()
            .map_err(|e| format!("PDF flush error: {}", e))
    }
}

/// Streaming PDF 1.4 writer: writes each page's image XObject, content stream, and page dictionary
/// immediately to disk so memory usage stays bounded to one decoded page at a time.
pub struct StreamingPdfWriter {
    writer: CountingWriter<BufWriter<File>>,
    offsets: Vec<Option<u64>>,
    page_obj_ids: Vec<usize>,
    catalog_id: usize,
    pages_id: usize,
    next_obj_id: usize,
}

impl StreamingPdfWriter {
    pub fn create(path: &Path) -> Result<Self, String> {
        if let Some(parent) = path.parent() {
            if !parent.as_os_str().is_empty() {
                std::fs::create_dir_all(parent)
                    .map_err(|e| format!("Cannot create parent directory: {}", e))?;
            }
        }
        let file = File::create(path)
            .map_err(|e| format!("Cannot create PDF '{}': {}", path.display(), e))?;
        let mut writer = CountingWriter::new(BufWriter::with_capacity(64 * 1024, file));

        // PDF 1.4 header + binary comment bytes
        writer.write_bytes(b"%PDF-1.4\n%\xE2\xE3\xCF\xD3\n")?;

        // Reserve object IDs: 0 = free head, 1 = Catalog, 2 = Pages, 3+ = dynamic page objects
        let offsets = vec![None, None, None];

        Ok(Self {
            writer,
            offsets,
            page_obj_ids: Vec::new(),
            catalog_id: 1,
            pages_id: 2,
            next_obj_id: 3,
        })
    }

    fn alloc_id(&mut self) -> usize {
        let id = self.next_obj_id;
        self.next_obj_id += 1;
        self.offsets.push(None);
        id
    }

    fn begin_object(&mut self, obj_id: usize) -> Result<(), String> {
        self.offsets[obj_id] = Some(self.writer.bytes_written);
        self.writer.write_str(&format!("{} 0 obj\n", obj_id))
    }

    fn end_object(&mut self) -> Result<(), String> {
        self.writer.write_str("endobj\n")
    }

    pub fn add_page(
        &mut self,
        encoded: &EncodedImage,
        placement: &PagePlacement,
    ) -> Result<(), String> {
        let image_id = self.alloc_id();
        let content_id = self.alloc_id();
        let page_id = self.alloc_id();

        // 1. Write Image XObject
        self.begin_object(image_id)?;
        match encoded {
            EncodedImage::FlateRgb {
                width,
                height,
                data,
            } => {
                self.writer.write_str(&format!(
                    "<< /Type /XObject /Subtype /Image /Width {} /Height {} /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /FlateDecode /Length {} >>\nstream\n",
                    width,
                    height,
                    data.len()
                ))?;
                self.writer.write_bytes(data)?;
                self.writer.write_str("\nendstream\n")?;
            }
            EncodedImage::Jpeg {
                width,
                height,
                data,
            } => {
                self.writer.write_str(&format!(
                    "<< /Type /XObject /Subtype /Image /Width {} /Height {} /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length {} >>\nstream\n",
                    width,
                    height,
                    data.len()
                ))?;
                self.writer.write_bytes(data)?;
                self.writer.write_str("\nendstream\n")?;
            }
        }
        self.end_object()?;

        // 2. Write Content Stream
        let content = format!(
            "q\n{:.4} 0 0 {:.4} {:.4} {:.4} cm\n/Im0 Do\nQ\n",
            placement.draw_w, placement.draw_h, placement.draw_x, placement.draw_y
        );
        self.begin_object(content_id)?;
        self.writer.write_str(&format!(
            "<< /Length {} >>\nstream\n{}endstream\n",
            content.len(),
            content
        ))?;
        self.end_object()?;

        // 3. Write Page Dictionary
        self.begin_object(page_id)?;
        self.writer.write_str(&format!(
            "<< /Type /Page /Parent {} 0 R /MediaBox [0 0 {:.4} {:.4}] /Resources << /XObject << /Im0 {} 0 R >> >> /Contents {} 0 R >>\n",
            self.pages_id, placement.page_w_pt, placement.page_h_pt, image_id, content_id
        ))?;
        self.end_object()?;

        self.page_obj_ids.push(page_id);
        Ok(())
    }

    pub fn finish(mut self) -> Result<u64, String> {
        if self.page_obj_ids.is_empty() {
            return Err("Cannot finalize PDF with zero pages".to_string());
        }

        // Write Pages node (id = 2)
        let kids: String = self
            .page_obj_ids
            .iter()
            .map(|id| format!("{} 0 R", id))
            .collect::<Vec<_>>()
            .join(" ");
        self.begin_object(self.pages_id)?;
        self.writer.write_str(&format!(
            "<< /Type /Pages /Kids [{}] /Count {} >>\n",
            kids,
            self.page_obj_ids.len()
        ))?;
        self.end_object()?;

        // Write Catalog node (id = 1)
        self.begin_object(self.catalog_id)?;
        self.writer.write_str(&format!(
            "<< /Type /Catalog /Pages {} 0 R >>\n",
            self.pages_id
        ))?;
        self.end_object()?;

        // Write xref table
        let xref_offset = self.writer.bytes_written;
        let total_objs = self.next_obj_id;
        self.writer
            .write_str(&format!("xref\n0 {}\n", total_objs))?;
        self.writer.write_str("0000000000 65535 f \n")?;
        for id in 1..total_objs {
            let offset = self.offsets[id]
                .ok_or_else(|| format!("Missing xref offset for object {}", id))?;
            self.writer.write_str(&format!("{:010} 00000 n \n", offset))?;
        }

        // Trailer
        self.writer.write_str(&format!(
            "trailer\n<< /Size {} /Root {} 0 R >>\nstartxref\n{}\n%%EOF\n",
            total_objs, self.catalog_id, xref_offset
        ))?;
        self.writer.flush()?;
        Ok(self.writer.bytes_written)
    }
}
