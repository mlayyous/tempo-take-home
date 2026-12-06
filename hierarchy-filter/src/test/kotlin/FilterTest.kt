import kotlin.test.Test
import kotlin.test.assertEquals

class FilterTest {
  @Test
  fun testFilter() {
    val unfiltered: Hierarchy = ArrayBasedHierarchy(
      intArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11),
      intArrayOf(0, 1, 2, 3, 1, 0, 1, 0, 1, 1, 2))
    val filteredActual: Hierarchy = unfiltered.filter { nodeId -> nodeId % 3 != 0 }
    val filteredExpected: Hierarchy = ArrayBasedHierarchy(
      intArrayOf(1, 2, 5, 8, 10, 11),
      intArrayOf(0, 1, 1, 0, 1, 2))
    assertEquals(filteredExpected.formatString(), filteredActual.formatString())
  }

  // 1
  // - 2
  // - - 3
  // - 4
  // 5
  // - 6
  private val forest = hierarchy(1 to 0, 2 to 1, 3 to 2, 4 to 1, 5 to 0, 6 to 1)

  @Test
  fun emptyHierarchyStaysEmpty() {
    assertFiltered(hierarchy(), { true })
  }

  @Test
  fun singleNodeIsKeptWhenItPasses() {
    assertFiltered(hierarchy(7 to 0), { true }, 7 to 0)
  }

  @Test
  fun singleNodeIsRemovedWhenItFails() {
    assertFiltered(hierarchy(7 to 0), { false })
  }

  @Test
  fun everyNodeIsKeptWhenAllPass() {
    assertFiltered(forest, { true }, 1 to 0, 2 to 1, 3 to 2, 4 to 1, 5 to 0, 6 to 1)
  }

  @Test
  fun resultIsEmptyWhenNoNodePasses() {
    assertFiltered(forest, { false })
  }

  @Test
  fun failingRootRemovesItsWholeTreeButNotOtherTrees() {
    assertFiltered(forest, { it != 1 }, 5 to 0, 6 to 1)
  }

  @Test
  fun failingLeafRemovesOnlyThatLeaf() {
    assertFiltered(forest, { it != 3 }, 1 to 0, 2 to 1, 4 to 1, 5 to 0, 6 to 1)
  }

  @Test
  fun siblingAfterRemovedSubtreeIsKept() {
    // 3 passes but is under 2, so it goes; 4 is not under 2, so it stays
    assertFiltered(forest, { it != 2 }, 1 to 0, 4 to 1, 5 to 0, 6 to 1)
  }

  @Test
  fun failingLastRootRemovesTheTail() {
    assertFiltered(forest, { it != 5 }, 1 to 0, 2 to 1, 3 to 2, 4 to 1)
  }

  @Test
  fun failureMidwayDownAChainCutsTheRestOfTheChain() {
    val chain = hierarchy(1 to 0, 2 to 1, 3 to 2, 4 to 3, 5 to 4)
    assertFiltered(chain, { it != 3 }, 1 to 0, 2 to 1)
  }

  @Test
  fun removedSubtreeEndsWhenDepthReturnsToALevelAboveIt() {
    // 1
    // - 2        fails
    // - - 3
    // - - - 4
    // 5          depth drops from 3 to 0: no longer under 2
    val h = hierarchy(1 to 0, 2 to 1, 3 to 2, 4 to 3, 5 to 0)
    assertFiltered(h, { it != 2 }, 1 to 0, 5 to 0)
  }

  @Test
  fun failingNodesInsideAlreadyRemovedSubtreeDoNotAffectLaterNodes() {
    // 1 and 2 both fail; 4 is a separate tree and stays
    val h = hierarchy(1 to 0, 2 to 1, 3 to 2, 4 to 0, 5 to 1)
    assertFiltered(h, { it != 1 && it != 2 }, 4 to 0, 5 to 1)
  }

  @Test
  fun predicateIsNotCalledForDescendantsOfRemovedNodes() {
    val tested = mutableListOf<Int>()
    forest.filter { tested.add(it); it != 2 }
    assertEquals(listOf(1, 2, 4, 5, 6), tested) // 3 is never tested: it is under 2
  }

  @Test
  fun originalHierarchyIsNotChanged() {
    val before = forest.formatString()
    forest.filter { it % 2 == 0 }
    assertEquals(before, forest.formatString())
  }

  @Test
  fun deepChainIsHandledWithoutRecursion() {
    val n = 1_000_000
    val chain = ArrayBasedHierarchy(IntArray(n) { it }, IntArray(n) { it })
    val filtered = chain.filter { it != n / 2 }
    assertEquals(n / 2, filtered.size)
    assertEquals(n / 2 - 1, filtered.depth(filtered.size - 1))
  }

  private fun hierarchy(vararg nodes: Pair<Int, Int>): Hierarchy =
    ArrayBasedHierarchy(
      nodes.map { it.first }.toIntArray(),
      nodes.map { it.second }.toIntArray())

  private fun assertFiltered(input: Hierarchy, predicate: (Int) -> Boolean, vararg expected: Pair<Int, Int>) {
    assertEquals(hierarchy(*expected).formatString(), input.filter(predicate).formatString())
  }
}
