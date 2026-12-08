package com.refactorlab.api.service;

import com.refactorlab.api.dto.CodeSnippetResponse;
import com.refactorlab.api.dto.PageResponse;
import com.refactorlab.api.entity.CodeSnippet;

import java.util.List;
import java.util.Map;

public interface CodeSnippetService {

    List<CodeSnippet> findAll();

    List<CodeSnippet> findByLanguage(String theLanguage);

    CodeSnippet findById(int theId);

    CodeSnippet save(CodeSnippet theSnippet, String theOwnerUsername);

    CodeSnippet update(int theId, CodeSnippet theSnippet);

    CodeSnippet patch(int theId, Map<String, Object> thePatchPayload);

    void deleteById(int theId);

    PageResponse<CodeSnippetResponse> findPage(int page, int size, String sort, String direction,
                                               String language, String complexity, String bottleneck);
}
