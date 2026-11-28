package net.beholderface.ephemera.casting

/** Visits links in discovery order, retaining the original bound on expanded nodes. */
object LinkTraversal {
    fun <Node, Key> connected(
        start: Node,
        depth: Int,
        key: (Node) -> Key,
        neighbors: (Node) -> Sequence<Node>,
    ): List<Node> {
        val discovered = linkedMapOf(key(start) to start)
        val pending = ArrayDeque<Pair<Node, Int>>()
        pending.add(start to 0)
        while (pending.isNotEmpty()) {
            val (node, distance) = pending.removeFirst()
            if (distance > depth) continue
            for (neighbor in neighbors(node)) {
                if (discovered.putIfAbsent(key(neighbor), neighbor) != null) continue
                pending.add(neighbor to distance + 1)
            }
        }
        return discovered.values.toList()
    }
}
