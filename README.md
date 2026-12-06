# Tempo take-home

Two tasks:

| Folder | Task | Deliverable |
|--------|------|-------------|
| `cache-review/` | Review `SimpleCache` for production use | [`REVIEW.md`](cache-review/REVIEW.md) (brief in `TASK.md`) |
| `hierarchy-filter/` | Implement `Hierarchy.filter` and add tests | `src/main/kotlin/Hierarchy.kt`, `src/test/kotlin/FilterTest.kt` (original file: `TASK-original.kt`) |

## How to run

Requires a JDK (17 or newer) to run Gradle. The Gradle wrapper downloads Gradle itself, and JDK 21 for compiling if it is not installed.

```
./gradlew test          # macOS / Linux
gradlew.bat test        # Windows
```

## Task 1: cache review

The review groups the issues by priority (must fix before production, should fix, minor), with the impact and a short fix for each, using the load figures from the brief.
It ends with a recommendation to use Caffeine instead of a hand-written cache.

## Task 2: `Hierarchy.filter`

**Approach.** A single pass over the nodes in DFS order, O(n) time.
In this layout, the nodes under a node are the ones that follow it with a greater depth.
When a node fails the predicate, its depth is remembered and every following node deeper than it is skipped, without calling the predicate on it.
The first node at the same depth or shallower is no longer under the failed node, so normal processing resumes.
Kept nodes keep their original depth, because their parents are always kept too.
Results are written into `IntArray`s sized for the worst case and trimmed at the end, which avoids boxing and calling the predicate twice.

**Tests** cover the given example plus: empty input, single node, all pass, none pass, a failing root, a failing leaf, the sibling after a removed subtree, a failure at the end, a failure midway down a chain, the depth dropping several levels at once, failures nested inside a removed subtree, the predicate not being called for removed nodes, the input being left unchanged, and a 1,000,000-node chain (no recursion).

**Assumptions.**
- The input satisfies the invariants in the task description (same array lengths, first depth 0, depth rises by at most 1). `filter` does not validate them.
- The predicate has no side effects that depend on being called for every node: it is not called for nodes under a failed node.
- The original `Hierarchy` and `ArrayBasedHierarchy` are left unchanged. Note that `ArrayBasedHierarchy` keeps the caller's arrays without copying them.
