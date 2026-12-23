package com.helpdesk.ai.controller;


import com.helpdesk.ai.dto.request.CreateAgentRequest;
import com.helpdesk.ai.dto.response.PageResponse;
import com.helpdesk.ai.dto.response.SupportAgentResponse;
import com.helpdesk.ai.service.SupportAgentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
// Single Responsibiltiy, separtion of concern, and constructor injection
@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/agents")
public class SupportAgentController {

    private final SupportAgentService supportAgentService;

    /** Creates a support agent. Returns 201 on success. */
    @PostMapping
    public ResponseEntity<SupportAgentResponse> createAgent(@Valid @RequestBody CreateAgentRequest createAgentRequest){
        log.info("Create support agent request received.");
        return ResponseEntity.status(201).body(this.supportAgentService.createAgent(createAgentRequest));
    }

    /** Lists active support agents with paging. */
    @GetMapping
    public ResponseEntity<PageResponse<SupportAgentResponse>> getActiveAgents(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size){
        log.debug("List active agents request received. page: {}, size: {}", page, size);
        return ResponseEntity.ok(this.supportAgentService.getActiveAgents(page,size));
    }
}
