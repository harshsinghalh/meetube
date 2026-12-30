"""Exercise the Android protocol assets in host QuickJS using only synthetic inputs."""
import json
import uuid
from pathlib import Path

import quickjs


def replay(case, messages):
    assets = Path(__file__).resolve().parents[2] / "joyride/kernel/runtime/skydive"
    code = "const timing = " + (assets / "timing.json").read_text() + ";\n"
    for name in ("commands", "android", "session", "peer"):
        for line in (assets / (name + ".mjs")).read_text().splitlines():
            if not line.startswith("import "):
                code += line.removeprefix("export ") + "\n"

    runtime = quickjs.Context()
    activated, ended, sent, actions = [], [], [], []
    alarms = set()
    ready, fields = [], []
    runtime.add_callable("protocolReady", lambda: ready.append(True))
    runtime.add_callable("reportValidation", lambda kind, field: fields.append((kind, field)))
    runtime.add_callable("takeMessage", lambda: current)
    runtime.add_callable("randomUUID", lambda: str(uuid.uuid4()))
    runtime.add_callable("utf8Size", lambda value: len(value.encode()))
    runtime.add_callable("alarm", lambda key, delay: alarms.add(key))
    runtime.add_callable("cancelAlarm", alarms.discard)
    runtime.add_callable("activate", lambda: activated.append(True))
    runtime.add_callable("dispatch", lambda *args: actions.append(args))
    runtime.add_callable("endCall", lambda *args: ended.append(args))
    runtime.add_callable("sendMessage", sent.append)
    runtime.eval(code + "void 0;")

    def post(kind, value):
        nonlocal current
        current = json.dumps(dict(type=kind, value=value))
        runtime.eval("pump()")
        while runtime.execute_pending_job():
            pass

    current = ""
    post("start", dict(id="fixture", task="", ink=True))
    assert ready == [True] and not activated
    for data in messages:
        assert not activated and not ended
        post("event", data)

    assert not actions and not sent
    if case in ("text", "binary"):
        assert activated == [True] and not ended and not alarms
    elif case == "invalid":
        # The Kotlin decoder stops malformed input before JS sees it.
        assert not activated and not ended
    else:
        assert not activated and len(ended) == 1 and not alarms
        if case == "mismatch":
            assert ended[0][4] == "SKYDIVE_MISMATCH"
        elif case in ("schema", "unlisted", "platform"):
            assert len(messages) == 1
            assert fields == [("invalid_value", {"schema": "drawing", "unlisted": "other", "platform": "platform"}[case])]
            if case == "platform":
                assert ended[0][3] is True
            else:
                assert ended[0][4] == "SKYDIVE_SCHEMA"
        elif case == "rejected":
            assert ended[0][1] is True
        else:
            raise ValueError(case)
    print(f"PASS QuickJS {case} activations={len(activated)} actions={len(actions)}", flush=True)
