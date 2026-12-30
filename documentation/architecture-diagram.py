# Draws architecture-diagram.png. Run: python3 architecture-diagram.py   (needs matplotlib)
from pathlib import Path
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.patches import FancyBboxPatch, FancyArrowPatch

INK = "#2b2b2b"; MUTED = "#6b6b6b"
fig, ax = plt.subplots(figsize=(18.6, 9.6), dpi=110)
ax.set_xlim(0, 18.6); ax.set_ylim(0, 9.6); ax.axis("off")

def box(cx, cy, w, h, title, sub, fill="#ffffff", edge=INK, dashed=False):
    ax.add_patch(FancyBboxPatch((cx - w/2, cy - h/2), w, h, boxstyle="round,pad=0.02,rounding_size=0.18",
                 fc=fill, ec=edge, lw=1.4, ls="--" if dashed else "-", zorder=2))
    n = sub.count("\n") + 1
    ty, sy = (cy + 0.17, cy - 0.27) if n < 3 else (cy + 0.5, cy - 0.2)
    ax.text(cx, ty, title, ha="center", va="center", fontsize=12.5, fontweight="bold", color=INK, zorder=3)
    ax.text(cx, sy, sub, ha="center", va="center", fontsize=9.3, color=MUTED, zorder=3, linespacing=1.35)

def arrow(p, q, label=None, lx=0, ly=0.14, color=INK, rad=0.0, ha="center"):
    ax.add_patch(FancyArrowPatch(p, q, arrowstyle="-|>", mutation_scale=14, lw=1.3, color=color,
                 connectionstyle=f"arc3,rad={rad}", zorder=1, shrinkA=0, shrinkB=0))
    if label:
        ax.text((p[0]+q[0])/2 + lx, (p[1]+q[1])/2 + ly, label, ha=ha, va="center", fontsize=8.8, color=color, zorder=4,
                bbox=dict(fc="white", ec="none", pad=1.2))

ax.text(0.4, 9.2, "Document management system: services and message flow", fontsize=16, fontweight="bold", color=INK, va="center")
ax.text(0.4, 8.8, "Everything except Google Gemini and the browser or phone runs in docker compose.", fontsize=10, color=MUTED, va="center")

def label(x, y, t, ha="center"):
    ax.text(x, y, t, fontsize=8.8, color=INK, ha=ha, va="center", zorder=5, bbox=dict(fc="white", ec="none", pad=1.2))

# clients
box(1.9, 7.6, 2.8, 1.1, "swen3ui", "React + nginx, port 80")
box(1.9, 5.9, 2.8, 1.1, "mobile app", "Expo (React Native)")
# rest
box(5.7, 6.9, 3.4, 1.8, "swen3rest", "Spring Boot, port 8080\nREST API, services, DTO mappers")
# rabbit
box(10.2, 6.9, 3.8, 2.4, "RabbitMQ", "ocr.queue\nfanout document.ocr-completed\nsummary.queue", fill="#f4f1ea")
# workers + gemini
box(14.4, 7.7, 3.0, 1.3, "genai-worker", "summary from OCR text")
box(14.4, 4.7, 3.0, 1.5, "ocr-worker", "Ghostscript + Tesseract\nOCR step and indexing step")
box(17.6, 7.7, 2.0, 1.3, "Google Gemini", "external API", dashed=True, fill="#fafafa")
# stores
box(3.2, 2.7, 2.8, 1.2, "PostgreSQL", "documents, labels, summaries,\naccess log (port 5433)")
box(6.8, 2.7, 2.6, 1.2, "MinIO", "original PDFs\nports 9000, 9001")
box(10.4, 2.7, 2.8, 1.2, "Elasticsearch", "full-text index, port 9200")
# batch
box(4.6, 0.8, 2.8, 1.0, "batch-service", "Spring scheduler, daily 01:00")

# clients -> rest
arrow((3.3, 7.6), (4.0, 7.3)); label(3.65, 8.05, "HTTP /api")
arrow((3.3, 5.9), (4.0, 6.5))
# rest -> stores
arrow((4.6, 6.0), (3.4, 3.3)); label(3.55, 4.9, "rows")
arrow((5.7, 6.0), (6.6, 3.3)); label(6.55, 4.9, "PDFs")
arrow((6.9, 6.0), (9.6, 3.3)); label(8.75, 4.7, "search,\nrename")
# rest <-> rabbit
arrow((7.4, 7.35), (8.3, 7.35)); label(7.85, 7.7, "OCR job")
arrow((8.3, 6.45), (7.4, 6.45)); label(7.85, 6.1, "results")
# rabbit <-> genai-worker
arrow((12.1, 7.95), (12.9, 7.95)); label(12.5, 8.35, "OCR text")
arrow((12.9, 7.45), (12.1, 7.45)); label(12.5, 7.05, "summary")
arrow((15.9, 7.7), (16.6, 7.7)); label(16.25, 8.25, "prompt")
# rabbit <-> ocr-worker
arrow((12.0, 6.0), (13.0, 5.3)); label(12.15, 5.35, "job")
arrow((13.3, 5.45), (12.4, 6.1)); label(13.75, 6.15, "OCR text")
# ocr-worker -> stores
arrow((13.1, 4.1), (11.8, 3.1)); label(12.95, 3.45, "index text")
arrow((13.0, 4.3), (8.1, 3.3), rad=0.0); label(10.75, 4.0, "fetch PDF")
# batch
arrow((4.0, 1.3), (4.0, 2.1)); label(4.9, 1.7, "entries")
box(1.2, 0.8, 1.9, 1.0, "batch-data/", "XML files", dashed=True, fill="#fafafa")
arrow((2.15, 0.8), (3.2, 0.8)); label(2.7, 1.1, "reads")

# legend steps
steps = ["1  Upload: swen3rest saves the row, stores the PDF in MinIO and queues an OCR job.",
         "2  The ocr-worker fetches the PDF, runs Ghostscript and Tesseract and publishes the text.",
         "3  Three consumers get the text: the index step (Elasticsearch), swen3rest (database) and the genai-worker.",
         "4  The genai-worker asks Gemini for a summary and sends it to swen3rest through summary.queue."]
for i, t in enumerate(steps):
    ax.text(7.2, 1.55 - i*0.4, t, fontsize=9.2, color=INK, va="center")
plt.savefig(str(Path(__file__).with_name("architecture-diagram.png")), bbox_inches="tight", facecolor="white")
