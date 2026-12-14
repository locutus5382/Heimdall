"""Check the package and version actually emitted by the Odin QA build."""
import re
import sys
from pathlib import Path


def verify_identity(source: str, badging: str) -> str:
    packages = [line for line in badging.splitlines() if line.startswith("package: ")]
    if len(packages) != 1:
        raise ValueError("Expected exactly one APK package declaration")
    fields = dict(re.findall(r"(\w+)='([^']*)'", packages[0]))
    for key in ("applicationId", "versionCode", "versionName"):
        pattern = r"(\d+)" if key == "versionCode" else r'"([^"]+)"'
        declarations = re.findall(r"(?m)^[ \t]*" + key + r"\s*=\s*" + pattern + r"[ \t]*$", source)
        if len(declarations) != 1:
            raise ValueError(f"Cannot determine {key} from the Android build file")
        actual = fields.get("name" if key == "applicationId" else key)
        if declarations[0] != actual:
            raise ValueError(f"{key} mismatch: expected {declarations[0]}, received {actual}")
    return packages[0]


if __name__ == "__main__":
    try:
        print(verify_identity(Path("app/build.gradle.kts").read_text(encoding="utf-8"), sys.stdin.read()))
    except ValueError as error:
        raise SystemExit(str(error))
