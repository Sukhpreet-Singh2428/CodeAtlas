# CodeAtlas — Graph Engine & Algorithm Design

> **Module:** `backend/analysis-core` (pure Java 21 — zero Spring, zero JGraphT)
> **Edge Direction Invariant:** Directed edge `A → B` ALWAYS means **file `A` imports/depends on file `B`**.

---

## 1. Graph Data Structure

`DependencyGraph` stores nodes indexed by canonical string `fileId` (and normalized relative path lookup):

- `Map<String, FileNode> nodes` — vertex metadata ($O(1)$ lookup).
- `Map<String, Set<String>> forwardAdj` — outgoing adjacency list (`A → B`, files `A` imports). Uses `LinkedHashSet` for deterministic iteration order.
- `Map<String, Set<String>> reverseAdj` — incoming adjacency list (`B → A`, files that import `B`). Maintained simultaneously during construction.
- `Map<EdgeKey, List<DependencyEdge>> edgeMetadata` — preserves every raw import statement (line, column, specifier, kind, type-only flag) even when multiple statements connect the same pair `(A, B)`.

**Why both `forwardAdj` and `reverseAdj`?**
- Dependency exploration asks: *"What does `A` import?"* → reads `forwardAdj.get(A)` in $O(\text{out-degree}(A))$.
- Change-impact analysis asks: *"If `B` changes, what could break?"* → traverses `reverseAdj.get(B)` in $O(\text{reachable dependents})$, avoiding an $O(V + E)$ scan to invert the graph per query.

**Space Complexity:** $O(V + E)$ where $V$ is source files and $E$ is unique directed edges (plus $O(S)$ for raw statement metadata, $S \ge E$).

---

## 2. Core Algorithms

### A. Breadth-First Search (`BfsTraversal`)
- **Purpose:** Level-by-level traversal on forward or reverse graph; shortest paths (minimum import hops) between files; distance-indexed reachable sets.
- **Data Structures:** `ArrayDeque<String>` queue, `Set<String>` visited, `Map<String, Integer>` distances, `Map<String, String>` parent pointers.
- **Complexity:** Time $O(V + E)$, Space $O(V)$.
- **Note:** Iterative queue avoids stack overflow on deep dependency chains.

### B. Depth-First Search (`DfsTraversal`)
- **Purpose:** Connected exploration, post-order/pre-order visitation, structural reachability.
- **Complexity:** Time $O(V + E)$, Space $O(V)$.
- **Note:** Supports iterative or recursion-safe traversal across disconnected components.

### C. Directed Cycle Detection (`CycleDetector`)
- **Algorithm:** 3-Color DFS (`WHITE` = unvisited, `GRAY` = on active recursion stack, `BLACK` = completely explored).
- **Key Insight:** In a *directed* graph, encountering a `BLACK` node is NOT a cycle (it's a diamond/DAG cross or forward edge). Only encountering a `GRAY` node (a **back edge** to an ancestor currently on the stack) proves a directed cycle.
- **Handles:**
  - Self-loop (`A → A`) — `A` is `GRAY` when inspecting its own outgoing edge.
  - Two-node cycle (`A → B → A`).
  - Longer cycles (`A → B → C → A`).
  - Disconnected components (outer loop visits every `WHITE` vertex).
  - Acyclic DAGs & diamond shapes (`A → B`, `A → C`, `B → D`, `C → D` returns zero cycles).
- **Output:** `CycleDetectionResult(boolean hasCycle, List<CyclePath> sampleCycles)`.
- **Complexity:** Time $O(V + E)$, Space $O(V)$.

### D. Strongly Connected Components (`TarjanSccFinder`)
- **Choice:** **Tarjan's Algorithm** (single DFS pass; directly matches Stitch screen `09_circular_dependencies`: *"STRONGLY CONNECTED COMPONENTS (TARJAN SCC)"*).
- **Key State:**
  - `discoveryIndex[v]` (time when first visited).
  - `lowLink[v]` (lowest discovery index reachable from `v` using tree edges and at most one back/cross edge to a node currently on the stack).
  - `Deque<String> tarjanStack` + `Set<String> onStack` ($O(1)$ membership check).
- **Component Extraction:** When `lowLink[v] == discoveryIndex[v]`, `v` is the root of an SCC — pop stack until `v` is popped.
- **Cyclic SCC Rule:** An SCC is **cyclic** if `members.size() > 1` OR (`members.size() == 1` AND the single node has a self-loop `v → v`).
- **Derived Outputs:**
  - Every cyclic SCC's internal edges (`u → v` where both `u, v ∈ SCC`) are marked `isCycleEdge = true`.
  - A representative simple cycle path is extracted per cyclic SCC via BFS/DFS inside the SCC subgraph for UI display.
- **Why Tarjan over Kosaraju?** Single DFS pass without building a second transposed graph pass; equally $O(V + E)$. (Kosaraju is cleaner to explain conceptually as 2-pass finish-time DFS on $G$ and $G^T$, noted as the primary alternative.)
- **Complexity:** Time $O(V + E)$, Space $O(V)$.

### E. Topological Sorting (`TopologicalSorter`)
- **Algorithm:** **Kahn's Algorithm** (in-degree / dependency-count queue).
- **Direction Semantics:** For build/dependency ordering (`DEPENDENCY_FIRST`), a file with **zero outgoing internal imports** (depends on nothing inside the project) is ready first. We initialize `remainingDeps[u] = outDegree(u)`, enqueue all `u` with `remainingDeps[u] == 0`, and when popping `u`, decrement `remainingDeps[p]` for every `p` in `reverseAdj.get(u)`.
- **Cycle Handling:** If `result.size() < V`, the graph contains at least one cycle. Return `TopologicalOrderResult.unavailable(blockedNodes, reason)` instead of a partial misleading ordering.
- **Alternative:** Reverse DFS post-order (also $O(V + E)$), but Kahn's naturally exposes exact cycle-blocked nodes and runs purely iteratively.
- **Complexity:** Time $O(V + E)$, Space $O(V)$.

### F. Change Impact Analysis (`ImpactAnalyzer`)
- **Question Answered:** *"If source file `T` is modified, which other files directly or transitively depend on `T`, how many hops away are they, and along which import path?"*
- **Algorithm:** BFS starting at `T` over **`reverseAdj`** (incoming edges):
  - `distance == 1` → **direct dependents** (files that directly import `T`).
  - `distance >= 2` → **transitive dependents** (indirectly affected through intermediate files).
  - Target `T` itself is excluded from affected counts (even if `T` participates in a cycle — `visited` prevents re-entering `T` and infinite looping!).
  - Path reconstruction: follow parent pointers from dependent `d` back to `T` to emit `shortestPath` oriented in import direction: `d → ... → T`.
- **No Arbitrary AI Score:** All reported metrics are exact graph properties:
  - `directDependentCount`
  - `transitiveDependentCount`
  - `totalAffectedCount`
  - `affectedPercentage = (totalAffectedCount / totalGraphFiles) * 100`
  - `maxTraversalDepth`
  - `affectedFolders` (distinct parent directories of affected files)
- **Complexity:** Time $O(V + E)$ worst-case (actually $O(V_{\text{affected}} + E_{\text{affected}})$), Space $O(V)$.

---

## 3. Complexity Summary Table

| Algorithm | Time | Space | Implementation |
|---|---|---|---|
| Graph Construction | $O(V + S)$ | $O(V + E + S)$ | Forward + reverse `LinkedHashSet` adjacency lists |
| BFS / Reverse BFS | $O(V + E)$ | $O(V)$ | Iterative `ArrayDeque` |
| DFS | $O(V + E)$ | $O(V)$ | Iterative / explicit stack or guarded recursion |
| Directed Cycle Detection | $O(V + E)$ | $O(V)$ | 3-color DFS (`WHITE`/`GRAY`/`BLACK`) |
| Tarjan's SCC | $O(V + E)$ | $O(V)$ | Single-pass DFS + `lowLink` + stack |
| Kahn's Topological Sort | $O(V + E)$ | $O(V)$ | Iterative `ArrayDeque` on outgoing dependency count |
| Change Impact Analysis | $O(V + E)$ | $O(V)$ | Reverse-graph BFS with parent-pointer path reconstruction |

*(Note on recursion depth: For very large synthetic graphs with long chains — e.g. 5,000-node linear chain — implementing Tarjan's SCC and 3-color DFS **iteratively** with explicit frames guarantees zero `StackOverflowError` on the default JVM stack!)*

---

## 4. Planned Unit Test Matrix (`analysis-core`)

1. Empty graph (0 nodes, 0 edges).
2. Single isolated node (no self-loop).
3. Single node with self-loop (`A → A` → cycle + cyclic SCC of size 1 + topo unavailable).
4. Single directed edge (`A → B` → impact of `B` is `[A]`, impact of `A` is `[]`).
5. Disconnected components (multiple isolated trees + one cyclic component).
6. Diamond DAG (`A → B`, `A → C`, `B → D`, `C → D` → acyclic, shortest path distance 2, NOT falsely flagged as cycle).
7. Multiple dependency paths of unequal length (`A → B → D` and `A → D` → BFS distance to `D` is 1, shortest path `[A, D]`).
8. Two-node cycle (`A ↔ B`).
9. Long cycle (`A → B → C → D → E → A`) + incoming tail entering cycle (impact BFS must terminate cleanly without revisiting target).
10. Multiple distinct SCCs (cyclic + acyclic + bridge edge between two cyclic SCCs).
11. Multi-statement parallel edges (`A` imports `B` twice → 1 unique adjacency edge, 2 metadata entries).
12. Large synthetic graph (5,000 nodes, linear chain + random DAG/cycles) verifying correctness, no `StackOverflowError`, and measured execution latency.
