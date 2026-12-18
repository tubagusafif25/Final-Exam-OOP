#!/usr/bin/env python3
"""Builds Report.pdf: renders diagrams, fills report.html from the evidence files, prints with Chromium."""
import html, json, re, subprocess, sys, xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
REP = ROOT / "Report"
BUILD = REP / "_build"
EVID = ROOT / "evidence"
BUILD.mkdir(exist_ok=True)
(BUILD / "svg").mkdir(exist_ok=True)

def svg(name):
    out = BUILD / "svg" / f"{name}.svg"
    subprocess.run(["dot", "-Tsvg", str(REP / "diagrams" / f"{name}.dot"), "-o", str(out)], check=True)
    text = out.read_text(encoding="utf-8")
    text = text[text.index("<svg"):]
    # Scale to the page width but never above natural size.
    m = re.search(r'width="([\d.]+)pt" height="([\d.]+)pt"', text)
    w, h = float(m.group(1)), float(m.group(2))
    text = text.replace(m.group(0), f'width="{w:.0f}pt" height="{h:.0f}pt" style="max-width:100%;height:auto"', 1)
    return text

def sequence():
    x = {"h": 120, "s": 380, "p": 640}
    msgs = [
        ("h", "s", "HELLO {role:host} · QUIZ_LIST"), ("s", "h", "WELCOME · QUIZZES"),
        ("h", "s", "CREATE_ROOM {quizId}"), ("s", "h", "ROOM_CREATED {pin, hostToken}"),
        ("p", "s", "HELLO {role:player} · JOIN {pin, name}"), ("s", "p", "JOINED {token}"),
        ("s", "h", "LOBBY {players}"), ("h", "s", "START"),
        ("s", "p", "COUNTDOWN {3 s}  (also to host)"), ("s", "p", "QUESTION {text, options, limitMs}"),
        ("p", "s", "ANSWER {index, choice}"), ("s", "p", "ANSWER_ACK"),
        ("s", "h", "ANSWER_COUNT {answered, total}"), ("s", "h", "REVEAL {correct, counts}"),
        ("s", "p", "REVEAL {yourChoice, points, streak}"), ("h", "s", "NEXT"),
        ("s", "p", "LEADERBOARD {rows, yourRank}  (also to host)"),
    ]
    lines, texts = [], []
    for i, (a, b, label) in enumerate(msgs):
        y = 58 + i * 27
        x1, x2 = x[a], x[b]
        lines.append(f'<path d="M{x1} {y}H{x2 + (-6 if x2 > x1 else 6)}" marker-end="url(#ah)"/>')
        texts.append(f'<text x="{(x1 + x2) / 2}" y="{y - 5}">{html.escape(label)}</text>')
    return "\n".join(lines), "\n".join(texts)

def junit_seconds():
    root = ET.parse(EVID / "junit" / "TEST-junit-jupiter.xml").getroot()
    suite = root if root.tag == "testsuite" else root.find("testsuite")
    fails = int(suite.get("failures", 0)) + int(suite.get("errors", 0))
    if fails:
        sys.exit(f"JUnit report has {fails} failures: fix before building the report")
    return f'{float(suite.get("time")):.0f}', int(suite.get("tests"))

def rss_mb():
    rows = [l.split() for l in (EVID / "botswarm-2rooms-100.txt").read_text().splitlines()
            if re.match(r"^\s*[\d.]+\s+\d+\s*$", l)]
    return f"{max(int(r[1]) for r in rows) / 1024:.0f}"

def testcases():
    groups = {}
    for f in sorted((ROOT / "test").rglob("*Test.java")):
        names = re.findall(r'@DisplayName\("(TC-[^"]+)"\)', f.read_text(encoding="utf-8"))
        if names:
            groups[f.stem] = names
    out = ['<table><tr><th style="width:52pt">ID</th><th>Test case</th><th style="width:34pt">Result</th></tr>']
    for cls, names in groups.items():
        out.append(f'<tr><td colspan="3" style="background:#F4F5F9"><b>{cls}</b></td></tr>')
        for n in names:
            tid, _, desc = n.partition(" ")
            out.append(f'<tr><td>{tid}</td><td>{html.escape(desc)}</td><td class="pass">Pass</td></tr>')
    out.append("</table>")
    return "\n".join(out), sum(len(v) for v in groups.values())

def manual():
    data = json.loads((REP / "manual-results.json").read_text(encoding="utf-8"))
    items = data["items"]
    label = {"pass": ('<span class="pass">Pass</span>'), "fail": '<span class="fail">Fail</span>',
             "not-run": '<span class="small">Not run</span>', "unknown": '<span class="todo">Not recorded</span>'}
    rows = "".join(f'<tr><td>{i}</td><td>{html.escape(s)}</td><td>{label[st]}</td><td>{html.escape(n)}</td></tr>'
                   for i, s, st, n in items)
    env = data.get("environment") or ""
    recorded = [it for it in items if it[2] != "unknown"]
    head = ""
    if env:
        head += f"<p><b>Environment:</b> {html.escape(env)}</p>"
    if not recorded:
        head += ('<div class="warn"><b>Results not yet recorded.</b> The author tested the application by hand; '
                 'the per-step outcomes below are to be filled in from the checklist.</div>')
    passed = sum(1 for it in items if it[2] == "pass")
    tail = f'<p class="small">{passed} of {len(items)} steps passed.</p>' if recorded else ""
    usab = ""
    if data.get("tasks"):
        usab += f"<p>{html.escape(data['tasks'])}</p>"
    sus = data.get("sus") or []
    if sus:
        def score(a):
            return ((sum(a[0::2]) - 5) + (25 - sum(a[1::2]))) * 2.5
        scores = [score(a) for a in sus]
        mean = sum(scores) / len(scores)
        usab += (f"<p><b>SUS:</b> {len(sus)} participants, scores {', '.join(f'{s:.1f}' for s in scores)}; "
                 f"mean <b>{mean:.1f}</b> (benchmark 68).</p>")
        sus_text, sus_met = f"Mean {mean:.1f} from {len(sus)} participants", ("Yes" if mean >= 68 else "No")
    else:
        usab += ('<p>A SUS questionnaire and timed tasks are prepared in the checklist (sections D–E). '
                 'They were not run with other students before submission, so no usability score is claimed; '
                 'this remains future work (§7).</p>')
        sus_text, sus_met = "Not measured (no participants yet)", '<span class="todo">Open</span>'
    a1 = next((it for it in items if it[0] == "A1"), None)
    nfr04 = '<span class="pass">Yes</span>' if a1 and a1[2] == "pass" else "Yes on Linux; Windows see §5.6"
    table = ('<table><tr><th style="width:26pt">#</th><th>Step</th><th style="width:70pt">Result</th>'
             f'<th>Notes</th></tr>{rows}</table>')
    return head + table + tail + "<h3>Usability</h3>" + usab, sus_text, sus_met, nfr04

def main():
    tpl = (REP / "report.html").read_text(encoding="utf-8")
    secs, ntests = junit_seconds()
    tc_html, ntc = testcases()
    man, sus_text, sus_met, nfr04 = manual()
    seq_l, seq_t = sequence()
    values = {
        "repo": "https://github.com/tubagusafif25/Final-Exam-OOP",
        "date": "18 December 2026",
        "shots": (EVID / "screenshots").as_uri(),
        "junit-seconds": secs, "rss-mb": rss_mb(), "testcases": tc_html,
        "manual": man, "sus": sus_text, "sus-met": sus_met, "nfr04": nfr04,
        "seq-lines": seq_l, "seq-text": seq_t,
    }
    def fill(m):
        key = m.group(1)
        if key.startswith("svg:"):
            return svg(key[4:])
        return values[key]
    out = re.sub(r"\{\{([\w:-]+)\}\}", fill, tpl)
    left = re.findall(r"\{\{[^}]+\}\}", out)
    if left:
        sys.exit(f"Unfilled placeholders: {left}")
    (BUILD / "report.html").write_text(out, encoding="utf-8")
    print(f"tests in XML: {ntests}, test cases listed: {ntc}")
    subprocess.run(["node", str(REP / "print.js"), str(BUILD / "report.html"), str(REP / "Report.pdf")], check=True)

if __name__ == "__main__":
    main()
