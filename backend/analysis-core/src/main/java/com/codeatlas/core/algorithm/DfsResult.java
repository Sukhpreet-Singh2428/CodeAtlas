package com.codeatlas.core.algorithm;

import java.util.List;

/**
 * Pre-order and post-order visit sequences produced by {@link DfsTraversal}.
 */
public record DfsResult(
        List<String> visitOrder,
        List<String> postOrder
) {
    public DfsResult {
        visitOrder = List.copyOf(visitOrder);
        postOrder = List.copyOf(postOrder);
    }
}
