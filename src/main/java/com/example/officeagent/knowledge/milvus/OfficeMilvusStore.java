package com.example.officeagent.knowledge.milvus;

import com.example.officeagent.config.OfficeAgentProperties;
import io.milvus.client.MilvusServiceClient;
import io.milvus.grpc.DataType;
import io.milvus.grpc.MutationResult;
import io.milvus.grpc.SearchResults;
import io.milvus.param.IndexType;
import io.milvus.param.MetricType;
import io.milvus.param.R;
import io.milvus.param.RpcStatus;
import io.milvus.param.collection.CreateCollectionParam;
import io.milvus.param.collection.FieldType;
import io.milvus.param.collection.HasCollectionParam;
import io.milvus.param.collection.LoadCollectionParam;
import io.milvus.param.dml.InsertParam;
import io.milvus.param.dml.SearchParam;
import io.milvus.param.index.CreateIndexParam;
import io.milvus.response.SearchResultsWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@ConditionalOnProperty(prefix = "office-agent.knowledge", name = "mode", havingValue = "milvus")
public class OfficeMilvusStore {

    private static final Logger log = LoggerFactory.getLogger(OfficeMilvusStore.class);

    private final MilvusServiceClient client;
    private final OfficeAgentProperties properties;

    public OfficeMilvusStore(MilvusServiceClient client, OfficeAgentProperties properties) {
        this.client = client;
        this.properties = properties;
    }

    public String collection() {
        return properties.getMilvus().getCollection();
    }

    public void ensureCollection() {
        String name = collection();
        R<Boolean> has = client.hasCollection(HasCollectionParam.newBuilder()
                .withCollectionName(name).build());
        if (Boolean.TRUE.equals(has.getData())) {
            client.loadCollection(LoadCollectionParam.newBuilder().withCollectionName(name).build());
            return;
        }
        int dim = properties.getMilvus().getVectorDim();
        FieldType idField = FieldType.newBuilder()
                .withName("id").withDataType(DataType.Int64).withPrimaryKey(true).withAutoID(true).build();
        FieldType contentField = FieldType.newBuilder()
                .withName("content").withDataType(DataType.VarChar).withMaxLength(65535).build();
        FieldType sourceField = FieldType.newBuilder()
                .withName("source").withDataType(DataType.VarChar).withMaxLength(512).build();
        FieldType vectorField = FieldType.newBuilder()
                .withName("embedding").withDataType(DataType.FloatVector).withDimension(dim).build();

        client.createCollection(CreateCollectionParam.newBuilder()
                .withCollectionName(name)
                .withDescription("office-agent knowledge")
                .addFieldType(idField)
                .addFieldType(contentField)
                .addFieldType(sourceField)
                .addFieldType(vectorField)
                .build());

        client.createIndex(CreateIndexParam.newBuilder()
                .withCollectionName(name)
                .withFieldName("embedding")
                .withIndexType(IndexType.HNSW)
                .withMetricType(MetricType.COSINE)
                .withExtraParam("{\"M\":16,\"efConstruction\":256}")
                .build());

        R<RpcStatus> load = client.loadCollection(LoadCollectionParam.newBuilder()
                .withCollectionName(name).build());
        log.info("Milvus collection {} created, load={}", name, load.getStatus());
    }

    public void insert(List<String> contents, List<String> sources, List<List<Float>> vectors) {
        List<InsertParam.Field> fields = List.of(
                new InsertParam.Field("content", contents),
                new InsertParam.Field("source", sources),
                new InsertParam.Field("embedding", vectors)
        );
        R<MutationResult> resp = client.insert(InsertParam.newBuilder()
                .withCollectionName(collection())
                .withFields(fields)
                .build());
        if (resp.getStatus() != R.Status.Success.getCode()) {
            throw new IllegalStateException("Milvus insert failed: " + resp.getMessage());
        }
        log.info("Milvus inserted {} chunks into {}", contents.size(), collection());
    }

    public List<Hit> search(List<Float> vector, int topK) {
        SearchParam param = SearchParam.newBuilder()
                .withCollectionName(collection())
                .withVectorFieldName("embedding")
                .withVectors(List.of(vector))
                .withTopK(topK)
                .withMetricType(MetricType.COSINE)
                .withOutFields(List.of("content", "source"))
                .withParams("{\"ef\":64}")
                .build();
        R<SearchResults> response = client.search(param);
        if (response.getStatus() != R.Status.Success.getCode() || response.getData() == null) {
            throw new IllegalStateException("Milvus search failed: " + response.getMessage());
        }
        SearchResultsWrapper wrapper = new SearchResultsWrapper(response.getData().getResults());
        List<Hit> hits = new ArrayList<>();
        int size = wrapper.getRowRecords(0).size();
        for (int i = 0; i < size; i++) {
            SearchResultsWrapper.IDScore idScore = wrapper.getIDScore(0).get(i);
            hits.add(new Hit(
                    idScore.getScore(),
                    String.valueOf(wrapper.getRowRecords(0).get(i).get("content")),
                    String.valueOf(wrapper.getRowRecords(0).get(i).get("source"))
            ));
        }
        return hits;
    }

    public record Hit(float score, String content, String source) {
    }
}
