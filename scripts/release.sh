#!/usr/bin/env bash
# 发布脚本：校验 → 跑闸门 → 同步版本号 → 发布提交 → annotated tag
#
# 用法：scripts/release.sh 0.2.0 "一句话说明本次发布"
#
# 只做本地动作，不 push。推送由人工确认后执行：
#   git push origin main && git push origin v<版本>
#
# 前置条件：在 main 分支、工作区干净、CHANGELOG.md 已写好对应版本段。
# 参考：docs/adr/0001-版本控制与发布策略.md

set -euo pipefail

VERSION="${1:-}"
SUMMARY="${2:-}"

if [ -z "$VERSION" ] || [ -z "$SUMMARY" ]; then
  echo "用法：scripts/release.sh <版本号> \"<一句话说明>\"" >&2
  echo "示例：scripts/release.sh 0.2.0 \"v0.2.0：演示流程与文档定稿\"" >&2
  exit 1
fi

if ! printf '%s' "$VERSION" | grep -Eq '^[0-9]+\.[0-9]+\.[0-9]+$'; then
  echo "[release] 版本号必须是 MAJOR.MINOR.PATCH：$VERSION" >&2
  exit 1
fi

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

echo "[release] 1/6 校验分支与工作区"
BRANCH="$(git rev-parse --abbrev-ref HEAD)"
if [ "$BRANCH" != "main" ]; then
  echo "[release] 必须在 main 上发布，当前分支：$BRANCH" >&2
  exit 1
fi
if [ -n "$(git status --porcelain)" ]; then
  echo "[release] 工作区不干净，先提交或清理：" >&2
  git status --short >&2
  exit 1
fi

echo "[release] 2/6 校验 tag 与 CHANGELOG"
if git rev-parse -q --verify "refs/tags/v$VERSION" >/dev/null; then
  echo "[release] tag v$VERSION 已存在" >&2
  exit 1
fi
if ! grep -q "^## \[$VERSION\]" CHANGELOG.md; then
  echo "[release] CHANGELOG.md 缺少版本段：## [$VERSION] - YYYY-MM-DD" >&2
  exit 1
fi

echo "[release] 3/6 后端测试"
(cd backend && mvn -q test)

echo "[release] 4/6 前端测试与构建"
(cd frontend && npm test --silent && npm run build --silent)

echo "[release] 5/6 同步版本号"
sed -i "s|^  <version>.*</version>$|  <version>${VERSION}</version>|" backend/pom.xml
node -e "
const fs = require('fs');
const p = JSON.parse(fs.readFileSync('frontend/package.json', 'utf8'));
p.version = '${VERSION}';
fs.writeFileSync('frontend/package.json', JSON.stringify(p, null, 2) + '\n');
"

POM_VERSION="$(sed -n 's|^  <version>\(.*\)</version>$|\1|p' backend/pom.xml | head -n 1)"
PKG_VERSION="$(node -p "require('./frontend/package.json').version")"
if [ "$POM_VERSION" != "$VERSION" ] || [ "$PKG_VERSION" != "$VERSION" ]; then
  echo "[release] 版本同步失败：pom=$POM_VERSION package.json=$PKG_VERSION 期望=$VERSION" >&2
  exit 1
fi

echo "[release] 6/6 发布提交与 tag"
git add backend/pom.xml frontend/package.json
git commit -q -m "chore(release): v$VERSION"
git tag -a "v$VERSION" -m "$SUMMARY"

echo
echo "[release] 完成：$VERSION"
echo "  提交：$(git log --oneline -1)"
echo "  tag ：$(git cat-file -t "v$VERSION")"
echo "  推送：git push origin main && git push origin v$VERSION"
