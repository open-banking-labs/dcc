package cn.org.openbanking.dcc.client;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Optional L3 placement sent by REST/MCP clients; absent means one logical table. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PlacementRequest(ShardingRequest sharding, PartitioningRequest partitioning) {
}
