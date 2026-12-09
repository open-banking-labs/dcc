-- generated from [(${modelRef})]
CREATE TABLE [(${qualified})] (
[(${columns})][# th:if="${primaryKey}"],
  PRIMARY KEY ([(${primaryKey})])[/]
)[(${tableSuffix})][(${partitionClause})];
