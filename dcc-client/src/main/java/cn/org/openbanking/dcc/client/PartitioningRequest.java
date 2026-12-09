package cn.org.openbanking.dcc.client;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/** Wire form of {@code Partitioning}; count applies to HASH, interval to RANGE, values to LIST. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PartitioningRequest(String keyField, String type, Integer count, String interval,
                                  List<String> values) {
}
