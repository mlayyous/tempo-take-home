# Tempo take-home

- **Task 1, cache review:** [`cache-review/REVIEW.md`](cache-review/REVIEW.md)
- **Task 2, `Hierarchy.filter`:** [`hierarchy-filter/`](hierarchy-filter/src) (original file: `TASK-original.kt`)

## How to run

Needs a JDK 17+. The Gradle wrapper downloads everything else.

```
./gradlew test        # Windows: gradlew.bat test
```

## Approach

**Task 1.** Issues are grouped by priority (must fix, should fix, minor), each with its impact and a short fix. The recommendation is to use Caffeine instead of a hand-written cache.

**Task 2.** One pass over the nodes, O(n). When a node fails the predicate, the nodes after it that are deeper are its children, so they are skipped. Kept nodes keep their depth, because their parents are always kept too.

## Assumptions

- The input arrays are valid (same length, depths follow the rules in the task). `filter` does not check them.
- The predicate is not called for nodes under a failed node.
