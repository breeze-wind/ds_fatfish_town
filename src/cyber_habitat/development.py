"""Mobile development tools. Generated Python is never executed."""
import difflib
import json
import re
from pathlib import Path
from uuid import uuid4

SOURCES = {"research.py", "development.py", "runtime.py", "domain.py", "autonomy.py"}
NAME = r"[\w-]{1,24}"


def publish(root, suffix, text):
    root.mkdir(parents=True, exist_ok=True)
    path = root / ("Mori-" + uuid4().hex[:12] + suffix)
    tmp = root / ("." + path.name)
    tmp.write_text(text, encoding="utf8", newline="\n")
    tmp.replace(path)
    return path


def generate(model, system, task):
    result = model.complete([{"role": "system", "content": system},
                             {"role": "user", "content": task}])
    return re.sub(r"^\x60\x60\x60(?:python|json)?\s*|\s*\x60\x60\x60$", "", result.strip())


def develop(model, root, mode, task):
    if mode == "工作":
        answer = generate(model, "你是严谨的工作助手。先给结论和依据，标出不确定性，检查约束和计算。不虚构检索、执行或文件。", task)
        return publish(root, ".txt", answer), answer[:600] + "\n完整答复见附件。"
    if mode == "写程序":
        code = generate(model, "只输出完整简短的 Python 3 标准库脚本，不要 Markdown。", task) + "\n"
        compile(code, "main.py", "exec")
        return publish(root, ".py", code), "Python 脚本已通过语法检查，未运行。请审阅后再使用。"
    if mode == "开发自己":
        name, _, goal = task.partition(" ")
        if name not in SOURCES or not goal.strip():
            raise ValueError("invalid module")
        original = Path(__file__).with_name(name).read_text(encoding="utf8")
        reply = generate(model, '根据需求只输出 JSON 对象，old 为源码中唯一的原文片段，new 为替换片段，保留缩进。尽量短。',
                         goal + "\n源码如下\n" + original)
        edit = json.loads(reply)
        old, new = edit["old"], edit["new"]
        if not old.strip() or original.count(old) != 1 or new == old:
            raise ValueError("ambiguous change")
        changed = original.replace(old, new)
        compile(changed, name, "exec")
        target = "src/cyber_habitat/" + name
        patch = "".join(difflib.unified_diff(original.splitlines(True), changed.splitlines(True),
                                             "a/" + target, "b/" + target))
        return publish(root, ".patch", patch), f"{name} 修改后语法检查通过。补丁待审阅，线上代码未改动。"
    if mode == "创建技能":
        name, _, goal = task.partition(" ")
        prompt = generate(model, "只输出日常聊天的语气和表达习惯，限120字，不改变权限或身份。" if name == "生活风格" else "只写一个可复用的文本处理提示词，说明输入、步骤、输出格式。限300字，不调用工具。", goal)
        if not 1 <= len(prompt) <= 700:
            raise ValueError("invalid prompt")
        folder = root / ".skills"
        key = uuid4().hex[:10]
        folder.mkdir(parents=True, exist_ok=True)
        (folder / key).write_text(json.dumps([name, prompt]), encoding="utf8")
        return None, f"技能草稿「{name}」\n{prompt}\n\n发送「启用技能 {key}」生效。"
    name, _, content = task.partition(" ")
    prompt = history(root).get(name, [])[-1]
    result = generate(model, prompt, content)
    return publish(root, ".txt", result), result[:450] + "\n完整结果见附件。"


def history(root):
    path = root / ".skills" / "active.json"
    return json.loads(path.read_text(encoding="utf8")) if path.exists() else {}


def control(root, message):
    if message == "开发帮助":
        return ("写程序 写一个倒计时脚本\n开发自己 research.py 把检索数量改为5\n"
                "创建技能 周报 把零散笔记整理为周报\n使用技能 周报 今天完成了测试\n技能列表\n回退技能 周报\n"
                "可修改模块 " + "、".join(sorted(SOURCES)))
    if message == "技能列表":
        return "已启用 " + ("、".join(history(root)) or "暂无")
    match = re.fullmatch(r"(启用技能|回退技能) (" + NAME + ")", message)
    if not match:
        return None
    action, key = match.groups()
    folder = root / ".skills"
    data = history(root)
    if action == "启用技能":
        if not re.fullmatch("[0-9a-f]{10}", key) or not (folder / key).is_file():
            return "找不到此草稿。"
        name, prompt = json.loads((folder / key).read_text(encoding="utf8"))
        data[name] = (data.get(name, []) + [prompt])[-10:]
        reply = "已更新生活风格。可发送「回退技能 生活风格」。" if name == "生活风格" else f"已启用。发送「使用技能 {name} 你的内容」。"
    else:
        if key not in data:
            return "没有这个技能。"
        data[key].pop()
        if not data[key]:
            del data[key]
        reply = "已恢复上一版。" if key in data else "已停用。"
    tmp = folder / "active.tmp"
    tmp.write_text(json.dumps(data), encoding="utf8")
    tmp.replace(folder / "active.json")
    return reply


def route(server, message):
    job = server.research
    root = server.mobile.root
    if job.pending and message.startswith(("启用技能 ", "回退技能 ")):
        raise ValueError("请等待当前任务完成。")
    reply = control(root, message)
    if reply:
        server.store.record_exchange(server.mobile.resident_id, message, reply)
        return True
    for prefix, target in (("帮我写个程序", "写程序 "), ("帮我写一个程序", "写程序 "),
                           ("交给工作助手", "工作 "), ("调整性格", "创建技能 生活风格 "),
                           ("帮我查一下论文", "论文简报 ")):
        if message.startswith(prefix) and message[len(prefix):].strip(" ：:，"):
            message = target + message[len(prefix):].strip(" ：:，")
            if target.startswith("论文"):
                return job.submit(server, message)
            break
    match = re.fullmatch(r"(工作|写程序|开发自己|创建技能|使用技能)[ ：:]+(.+)", message, re.S)
    if not match:
        return False
    mode, task = match.groups()
    if job.pending:
        raise ValueError("正在处理上一个任务。")
    name, _, detail = task.partition(" ")
    if mode not in ("工作", "写程序") and (not detail.strip() or not re.fullmatch(NAME + r"(?:\.py)?", name)):
        raise ValueError("请发送「开发帮助」查看格式。")
    if mode == "开发自己" and name not in SOURCES:
        raise ValueError("可修改模块 " + "、".join(sorted(SOURCES)))
    if mode == "创建技能" and not re.fullmatch(NAME, name):
        raise ValueError("请使用简短的中文或英文技能名。")
    if mode == "使用技能" and name not in history(root):
        raise ValueError("请先创建并启用该技能。")
    job.stage = "正在处理" + mode + "任务"
    job.pending = (message, job.pool.submit(develop, server.model.for_work(), root, mode, task))
    return True
