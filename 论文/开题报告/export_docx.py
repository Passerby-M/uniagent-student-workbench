"""把本目录七栏开题报告导出为可编辑的 Word 审阅稿。"""

import argparse
from io import BytesIO
from pathlib import Path
import re

from docx import Document
from docx.enum.table import WD_CELL_VERTICAL_ALIGNMENT, WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt


BASE = Path(__file__).resolve().parent
CENTER = WD_ALIGN_PARAGRAPH.CENTER


def parse(source):
    header, *sections = re.split(r"(?m)^## ", source.strip())
    title, *fields = [s.strip() for s in header.splitlines() if s.strip()]
    info = dict(s.split("：", 1) for s in fields)
    if len(sections) != 8 or not sections[-1].startswith("指导教师意见"):
        raise ValueError("需要七个二级标题和指导教师意见栏")
    body = [part.strip().split("\n", 1) for part in sections[:7]]
    for (heading, _), prefix in zip(body, "一二三四五六七"):
        if not heading.startswith(prefix + "、"):
            raise ValueError(f"栏目顺序有误：{heading}")
    refs = re.findall(r"(?m)^\[(\d+)\] ", body[6][1])
    cited = re.findall(r"\[(\d+)\]", "".join(sections[:6]))
    if not refs or refs != list(dict.fromkeys(cited)) or refs != [
        str(i + 1) for i in range(len(refs))
    ]:
        raise ValueError("请核对正文引文及文后文献的编号和顺序")
    return title.removeprefix("# "), info, body, sections[-1].splitlines()[1:]


def write(p, text, *, align=None, bold=False, size=12):
    fmt = p.paragraph_format
    fmt.space_before = fmt.space_after = Pt(0)
    fmt.line_spacing = Pt(20 if size == 12 else 30)
    fmt.widow_control = True
    p.alignment = align
    run = p.add_run(text)
    run.bold = bold
    run.font.size = Pt(size)
    run.font.name = "Times New Roman"
    run._element.rPr.rFonts.set(qn("w:eastAsia"), "宋体")
    return p


def grid(container, rows, widths):
    table = container.add_table(rows=rows, cols=len(widths))
    table.autofit = False
    table.style = "Table Grid"
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    for col, width in zip(table.columns, widths):
        col.width = Cm(width)
        for cell in col.cells:
            cell.width = Cm(width)
            cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER
    return table


def schedule(cell, block):
    rows = [s.strip().strip("|").split("|") for s in block.splitlines() if s.strip()]
    if len(rows) < 3 or any(len(r) != 2 for r in rows) or "---" not in rows[1][0]:
        raise ValueError("进度计划须使用两列 Markdown 表格")
    del rows[1]
    table = grid(cell, len(rows), [4.6, 9.0])
    for index, (row, data) in enumerate(zip(table.rows, rows)):
        props = row._tr.get_or_add_trPr()
        props.append(OxmlElement("w:cantSplit"))
        if index == 0:
            props.append(OxmlElement("w:tblHeader"))
        for col, (c, value) in enumerate(zip(row.cells, data)):
            write(c.paragraphs[0], value.strip(), bold=index == 0,
                  align=CENTER if not col or not index else None)


def build(source):
    title, info, sections, opinion = parse(source)
    doc = Document()
    page = doc.sections[0]
    page.page_width, page.page_height = Cm(21), Cm(29.7)
    page.left_margin = page.right_margin = Cm(3.17)
    page.top_margin = page.bottom_margin = Cm(2.54)
    doc.core_properties.title = info["毕业设计题目"]
    doc.core_properties.author = "" if info["学生姓名"] == "待填写" else info["学生姓名"]
    write(doc.add_paragraph(), title, align=CENTER, bold=True, size=18)
    write(doc.add_paragraph(), f"届：{info['届别']}　学院：{info['学院']}　"
          f"专业：{info['专业']}　{info['填表日期']}", align=CENTER)
    t = grid(doc, 5, [1.44, 1.92, 5.0, 1.91, 4.39])
    for index, key in enumerate(["毕业设计题目", "学生姓名", "指导教师"]):
        cells = t.rows[index].cells
        t.rows[index].height = Cm(1)
        write(cells[0].merge(cells[1]).paragraphs[0], key, align=CENTER)
        if index == 0:
            write(cells[2].merge(cells[4]).paragraphs[0], info[key], align=CENTER)
        else:
            other = "学号" if index == 1 else "职称"
            for c, value in zip(cells[2:], [info[key], other, info[other]]):
                write(c.paragraphs[0], value, align=CENTER)

    body = t.cell(3, 0).merge(t.cell(3, 4))
    body.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.TOP
    for i, (heading, content) in enumerate(sections):
        p = body.paragraphs[-1] if i in (0, 6) else body.add_paragraph()
        write(p, heading, bold=True).paragraph_format.keep_with_next = True
        if i == 5:
            schedule(body, content)
            continue
        for text in content.splitlines():
            if not text.strip():
                continue
            sub = text.startswith("### ")
            p = write(body.add_paragraph(), text.removeprefix("### "), bold=sub)
            if sub:
                p.paragraph_format.keep_with_next = True
            elif i == 6:
                p.paragraph_format.left_indent = Pt(24)
                p.paragraph_format.first_line_indent = Pt(-24)
                p.paragraph_format.keep_together = True
            else:
                p.paragraph_format.first_line_indent = Pt(24)

    last = t.rows[-1]
    last._tr.get_or_add_trPr().append(OxmlElement("w:cantSplit"))
    write(last.cells[0].paragraphs[0], "指导教师意见", align=CENTER)
    note = last.cells[1].merge(last.cells[4])
    last.height = Cm(4.7)
    note.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.BOTTOM
    for text in opinion:
        if text.strip():
            write(note.add_paragraph(), text, align=WD_ALIGN_PARAGRAPH.RIGHT)
    return doc


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, default=BASE / "开题报告.md")
    parser.add_argument("--out", type=Path, default=BASE / "开题报告-审阅稿.docx")
    args = parser.parse_args()
    if args.out.suffix.lower() != ".docx" or args.out.exists():
        parser.error("请选择尚不存在的 .docx 路径，例如 --out 开题报告-v2.docx")
    source = args.source.read_text(encoding="utf-8-sig")
    buffer = BytesIO()
    build(source).save(buffer)
    buffer.seek(0)
    restored = Document(buffer)
    form = restored.tables[0]
    rows = form.cell(3, 0).tables[0].rows
    with args.out.open("xb") as output:
        output.write(buffer.getvalue())
    print(f"{args.out}，进度表 {len(rows)-1} 项，待填写 {source.count('待填写')} 处")


if __name__ == "__main__":
    main()
