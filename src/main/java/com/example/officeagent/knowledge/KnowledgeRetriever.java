package com.example.officeagent.knowledge;

import java.util.List;

public interface KnowledgeRetriever {

    String mode();

    List<KnowledgeChunk> search(String question, int topK);
}
