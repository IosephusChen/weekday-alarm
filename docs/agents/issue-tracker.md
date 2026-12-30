# Issue tracker：GitHub

本仓库的 issue / 规格（工程 skill 的 ticket）走 GitHub Issues，用 `gh` CLI 操作；在仓库目录内运行 `gh` 会自动从 `git remote` 推断仓库（`IosephusChen/weekday-alarm`）。

> 与项目现有交接规则的关系：发版与交接状态仍按 `AGENTS.md` / `PLAN.md` 交接条；新开 GitHub issue 后，把「下一步」摘要同步回 `PLAN.md` 交接条并附 issue 号，避免两处各写一份互相过期。

## 约定

- **创建 issue**：`gh issue create --title "..." --body "..."`。多行正文用 heredoc。
- **读 issue**：`gh issue view <number> --json number,title,body,labels,comments`。
- **列出 issue**：`gh issue list --state open --json number,title,body,labels,comments --jq '[.[] | {number, title, body, labels: [.labels[].name], comments: [.comments[].body]}]'`，按需要加 `--label` 与 `--state` 过滤。
- **把 issue 设为父 issue 的子 issue**：`gh issue create --parent <parent> ...`，或之后 `gh issue edit <parent> --add-sub-issue <child>`（`gh` 2.94+）。旧版 `gh`：`gh api --method POST repos/<owner>/<repo>/issues/<parent>/sub_issues -F sub_issue_id=<child-db-id>`（数据库 id，见下面「阻塞」）。没有子 issue 功能时，在子 issue 正文顶部写 `Part of #<parent>`。
- **阻塞**：GitHub 原生 issue 依赖，规范且界面可见。`gh issue create --blocked-by <n>,<n> ...` 或 `gh issue edit <child> --add-blocked-by <blocker>`（`gh` 2.94+）。旧版 `gh`：`gh api --method POST repos/<owner>/<repo>/issues/<child>/dependencies/blocked_by -F issue_id=<blocker-db-id>`，其中 `<blocker-db-id>` 是阻塞者的数字数据库 id（`gh api repos/<owner>/<repo>/issues/<n> --jq .id`，不是 `#number` 也不是 `node_id`）。依赖功能不可用时，在子 issue 正文顶部写一行 `Blocked by: #<n>, #<n>`。所有阻塞者都关闭才算解除阻塞。
- **统计未关闭的阻塞者**：`gh api repos/<owner>/<repo>/issues/<n> --jq .issue_dependencies_summary.blocked_by`（只算 open；0 表示可以开工）。`gh issue view <n> --json blockedBy` 也会列出已关闭的阻塞者，要过滤：`--jq '[.blockedBy.nodes[] | select(.state == "OPEN")] | length'`。
- **评论**：`gh issue comment <number> --body "..."`。
- **加 / 去标签**：`gh issue edit <number> --add-label "..."` / `--remove-label "..."`。
- **关闭**：先 `gh issue comment <number> --body "..."` 写说明，再 `gh issue close <number>`。对已关闭的 issue 用 `gh issue close --comment` 会丢评论但仍返回 0。

只往用户自己的仓库里提 issue。绝不往 `mattpocock/skills`（这些 skill 的来源仓库）提，除非用户拥有它。fork 里 `gh` 可能默认指向上游父仓库，所以每次会话第一次 `gh issue create` 前，先 `gh repo view --json nameWithOwner` 确认目标，不是用户的仓库就先问用户。

## PR 是否作为需求入口

**PRs as a request surface: no.**（如果这个仓库把外部 PR 当作功能请求，改成 `yes`；`/triage` 会读这个开关。）

设为 `yes` 时，PR 走与 issue 相同的标签和状态，用对应的 `gh pr` 命令：

- **读 PR**：`gh pr view <number>`，然后 `gh pr view <number> --comments`（非 TTY 下 `--comments` 只打印评论、不打印正文），diff 用 `gh pr diff <number>`。
- **列出待 triage 的外部 PR**：`gh api --paginate 'repos/{owner}/{repo}/pulls?state=open' --jq '.[] | select(.author_association | IN("OWNER","MEMBER","COLLABORATOR") | not) | {number, title, author: .user.login, author_association, labels: [.labels[].name]}'`。
- **评论 / 打标签 / 关闭**：`gh pr comment`、`gh pr edit --add-label`/`--remove-label`、`gh pr close`。

GitHub 的 issue 和 PR 共用一个编号空间，所以裸 `#42` 可能是 issue 也可能是 PR：先用 `gh pr view 42` 解析，不行再 `gh issue view 42`。

## 当 skill 说「publish to the issue tracker」

创建一条 GitHub issue。

## 当 skill 说「fetch the relevant ticket」

按上面的「读 issue」读取。

## Wayfinding 操作

`/wayfinder` 使用。**地图**是一个 issue，**子 issue** 是 ticket。

- **地图**：单条带 `wayfinder:map` 标签的 issue，正文放 Notes / Decisions-so-far / Fog。`gh issue create --label wayfinder:map`。
- **子 ticket**：用 GitHub 子 issue 关联到地图（见上面「把 issue 设为父 issue 的子 issue」）。子 issue 功能不可用时，把子 issue 加进地图正文的任务列表，并在子 issue 正文顶部写 `Part of #<map>`。标签：`wayfinder:<type>`（`research`/`prototype`/`grilling`/`task`）。被认领后 assign 给负责的开发者。
- **阻塞**：见上面「阻塞」。
- **前沿查询**：列出地图下未关闭、无 assignee、无未关闭阻塞者的子 issue，按地图顺序取第一个：`gh api --paginate repos/{owner}/{repo}/issues/<map>/sub_issues --jq '.[] | select(.state == "open" and (.assignees | length) == 0 and .issue_dependencies_summary.blocked_by == 0) | "#\(.number) \(.title)"'`。没有子 issue 功能时，改从地图任务列表读子 issue，跳过有 assignee 或在 `Blocked by` 行里有未关闭 issue 的。
- **认领**：`gh issue edit <n> --add-assignee @me`，是本次会话的第一次写操作。
- **解决**：`gh issue comment <n> --body "<answer>"`，然后 `gh issue close <n>`，再在地图的 `## Decisions so far` 标题下加一条上下文指针（gist + 链接）。
