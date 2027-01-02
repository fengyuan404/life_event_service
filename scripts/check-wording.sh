#!/usr/bin/env bash
# 术语与文案闸门：扫描仓库内的文件，禁止出现「课设 / 课程设计 / 演示 / demo / 课程作业 / 答辩」等表述。
#
# 规则来源：AGENTS.md §0.1 术语与对外表述（本机私有文件）与 docs/adr/0001。
#
# 用法：
#   scripts/check-wording.sh          # 扫描已跟踪文件
#   scripts/check-wording.sh --quiet  # 仅在命中时输出
#
# 扫描已跟踪文件 + 未跟踪的新文件（--untracked），但跳过 .gitignore 忽略的内容，
# 因此本机私有的开发文档、结构脚本、node_modules 都不会被误报。

set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

QUIET=0
[ "${1:-}" = "--quiet" ] && QUIET=1

# 单条正则：中文按字面匹配；demo 用词边界，避免误伤 demographic 之类英文单词；
# 不含单独的「作业」——CI 里的 job 也译作作业，会误报。
PATTERN='课设|课程设计|演示|(^|[^A-Za-z])[Dd][Ee][Mm][Oo]([^A-Za-z]|$)|课程作业|大作业|答辩'

# 两个文件按职责必须包含这些词（规则定义本身），排除在扫描外
EXCLUDES=(':(exclude)scripts/check-wording.sh' ':(exclude).githooks/commit-msg')

output=$(git grep --untracked -n -I -E -- "$PATTERN" -- . "${EXCLUDES[@]}" 2>/dev/null || true)

if [ -z "$output" ]; then
  [ "$QUIET" -eq 0 ] && echo "[check-wording] 通过：未发现禁用表述"
  exit 0
fi

count=$(printf '%s\n' "$output" | wc -l | tr -d ' ')
echo "$output" | sed 's/^/  /'
echo
echo "[check-wording] 发现 $count 处禁用表述，请按 AGENTS.md §0.1 的替换表改写："
echo "  演示 → 管理 / 查询 / 维护 / 业务     演示账号 → 初始账号"
echo "  演示库 → 业务库                      演示流程 / 演示闭环 → 核心流程"
echo "  课设 / 课程设计 / 课程作业 / 答辩 → 不出现（内部事实，不外化）"
exit 1
