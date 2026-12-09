package cn.org.openbanking.dcc.client;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Wire form of {@code Sharding}; null namePattern uses the server default. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ShardingRequest(Integer databaseCount, Integer tableCountPerDatabase, String keyField,
                              String namePattern) {
}
