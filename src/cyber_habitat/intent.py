"""Interpret everyday requests while keeping privileged operations out of model output."""
import re

from .development import SOURCES, history, route

NEGATIVE = re.compile(r"别帮|别给|不需要|不必|不想要|还没想好|算了|取消|举个例子|能不能写程序[？?]?$|能写程序吗|你会写|什么是|怎么写|如何写|做得到吗|不要|不用|先别|别再|不想|暂时不|别写|别查|别做|别改|假如|假设|如果|举例|比如说|只是问|只是聊|能做什么|怎么用|是什么意思|会不会写|会写.*吗[？?]?$")
PAPER = re.compile(r"论文|文献|题录")
ASK = "想查哪个方向的论文？发我一个公开主题或英文关键词就行。"
CODE_ASK = "想让这个程序做什么？说一下输入和想要的结果就行。"
GUIDE = """
你可以直接调用工作助手。用户明确想让你完成任务时，只返回一行【任务:类型】任务内容，不让用户背命令。
类型仅限 分析、脚本、论文、风格、技能、补丁。分析用于需要交付的规划、比较、整理或计算；脚本生成 Python 文件；
论文只填公开检索关键词；风格只起草聊天语气；技能填已启用技能名、空格和输入；补丁填模块.py、空格和修改要求。
结合前文理解省略的需求。缺少关键信息时只追问一件事。普通聊天、能力咨询、否定或引用示例时自然回答。
不能自行批准、取消、操控个人电脑、安装或承诺已完成操作。不要把私密信息当检索词。
"""


def private_command(message):
    if NEGATIVE.search(message):
        return None
    if re.fullmatch(r"(?:查查|看看|查看|看下|看一下)?(?:我的)?(?:电脑|Codex|开发)任务(?:的)?(?:进度|怎么样了|做完了吗|到哪了)[？?。]?",message,re.I):
        return "开发进度"
    match = re.match(r"^(?:请|麻烦)?(?:让|叫|用|交给)(?:我的)?(?:电脑上的?|电脑端的?)?(?:codex|电脑开发节点)(?:来|去)?(?:帮我|给我)?[，, ：:]*(.+)",message,re.I)
    if match and re.search(r"写|做|开发|编程|生成|实现",match[1]) and not re.search(r"怎么|如何|能否|吗[？?]?$",message):
        return "电脑开发 " + match[1]


def infer(message, recent, answer=""):
    if NEGATIVE.search(message):
        return None
    prev = recent[-1]["content"] if recent and recent[-1]["role"]=="assistant" else ""
    if not answer and not re.search("昨天|之前|上次|已经|在哪|怎么|能不能查论文|吗[？?]?$",message) and re.search(r"(?:帮我|给我|请|麻烦|能不能|我想|^(?:找|查|搜)).*(?:论文|文献)", message):
        query = re.search(r"(?:找|查|搜|检索)(?:找|一找|搜|一搜|查|一查|一下|几篇|一些|些|[一二三四五六七八九十0-9]+篇){0,3}(?:关于)?([\w +.-]{2,80}?)(?:相关的|相关|方向的|的)?(?:论文|文献)",message)
        if query and query[1].strip() not in ("关于","相关","一些","几篇","一下","方向"):
            topic = query[1].strip()
            if not re.search(r"令牌|密码|密钥|sk-|\d{8}|怎么|如何",message):
                return "论文简报 " + topic
    if prev in (ASK,CODE_ASK) and not re.search("天气|吃饭|聊聊|今天好|明天再|等下|再说",message) and not re.search(r"算了|取消|不查|不做|换个话题|[?？]|你好|再见|不需要",message):
        if prev == CODE_ASK:
            return "写程序 " + message
        if re.fullmatch(r"[\w +.,()（）-]{2,100}",message) and not re.search(r"令牌|密码|密钥|@|https?://|sk-|\d{8}",message):
            return "论文简报 " + message
    if re.fullmatch(r"(?:请|麻烦)?(?:帮我|给我|我想)?(?:找|查|搜|检索)(?:找|查|搜|一下|一找|一查|几篇|些|点|一下关于|一篇|相关的|[一二三四五六七八九十0-9]+篇)*(?:论文|文献)[吧。！!]*",message):
        return ASK
    if re.fullmatch(r"(?:请|麻烦)?(?:帮我|给我|我想)?(?:写|做|开发)(?:个|一个)?(?:python)?(?:程序|脚本|小工具)[吧。！!]*",message,re.I):
        return CODE_ASK
    if re.search(r"(?:帮我|给我|请|我想要|我需要|我要|能不能|来个|整一个).*(?:脚本|python|小程序|小工具|程序)",message,re.I) and not re.search(r"怎么|如何|为什么|解释|看懂|报错|分析|学会|能干嘛|微信|安卓",message):
        if re.search(r"做|写|生成|开发|整|想要|需要|来个",message):
            return "写程序 " + message
    if re.search(r"以后|从现在起|今后",message) and re.search(r"语气|说话|聊天|回复|称呼|叫我",message):
        return "调整性格 " + message
    if re.search(r"(帮我|给我|请|麻烦你|我需要|我想要).{0,12}(分析一下|做一份|列一份|制定|规划一下|对比一下|整理成|设计一份)",message) and not PAPER.search(message) and not re.search("ppt|word|excel|图片|视频",message,re.I):
        return "工作 " + message
    if re.search(r"(?:帮我|给我|我想要|我需要|能不能|整一个).*(?:倒计时|计算器|批量重命名|番茄钟|文件整理工具)",message) and re.search("写|做|开发|整一个|生成",message):
        return "写程序 " + message
    if not answer:
        return None
    proposal = re.fullmatch(r"【任务[:：](分析|脚本|论文|风格|技能|补丁)】\s*(.{1,900})",answer.strip(),re.S)
    if not proposal:
        return None
    kind, detail = proposal.groups()
    if kind == "论文":
        if (PAPER.search(message) and re.search("查|搜|找|检索|整理",message)
                and len(detail)<=100 and re.fullmatch(r"[\w +.,()（）-]+",detail)
                and not re.search(r"令牌|密码|密钥|sk-|\d{8}",detail)):
            return "论文简报 " + detail
    elif kind == "补丁":
        name = detail.split(" ")[0]
        if name in SOURCES and name in message and re.search("改|修|加",message):
            return "开发自己 " + name + " " + message
    elif kind == "技能" and " " in detail and detail.split(" ")[0] in message:
        return "使用技能 " + detail
    elif kind == "风格" and re.search("风格|语气|性格|说话|称呼",message):
        return "调整性格 " + message
    elif kind in ("脚本","分析"):
        return ("写程序 " if kind=="脚本" else "工作 ") + message + "\n结合上下文：" + detail


def dispatch(server, resident, message, answer=""):
    command = infer(message,server.store.conversation(resident,limit=2),answer)
    if not command:
        return None
    if command in (ASK,CODE_ASK):
        return command, server.store.record_exchange(resident,message,command)
    if command.startswith("使用技能 ") and command.split(" ")[1] not in history(server.mobile.root):
        return None
    if server.research.pending:
        return "busy",server.store.record_exchange(resident,message,"手上的任务还没结束，完成后再发我这条需求吧。")
    if not route(server,command) and not server.research.submit(server,command):
        return None
    server.research.pending = (message,server.research.pending[1])
    return server.research.stage,None
