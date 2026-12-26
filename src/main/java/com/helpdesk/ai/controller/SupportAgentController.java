package com.helpdesk.ai.controller;


import com.helpdesk.ai.dto.request.CreateAgentRequest;
import com.helpdesk.ai.dto.response.PageResponse;
import com.helpdesk.ai.dto.response.SupportAgentResponse;
import com.helpdesk.ai.service.SupportAgentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
// Single Responsibiltiy, separtion of concern, and constructor injection
@Tag(name = "Support Agents", description = "Create and list active support agents")
@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/agents")
public class SupportAgentController {

    private final SupportAgentService supportAgentService;

    /** Creates a support agent. Returns 201 on success. */
    @Operation(summary = "Create a support agent", description = "Creates a new active support agent with a unique email.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Support agent created"),
            @ApiResponse(responseCode = "400", description = "Validation error"),
            @ApiResponse(responseCode = "409", description = "Agent with this email already exists")
    })
    @PostMapping
    public ResponseEntity<SupportAgentResponse> createAgent(@Valid @RequestBody CreateAgentRequest createAgentRequest){
        log.info("Create support agent request received.");
        return ResponseEntity.status(201).body(this.supportAgentService.createAgent(createAgentRequest));
    }

    /** Lists active support agents with paging. */
    @Operation(summary = "List active support agents", description = "Returns a paginated list of active support agents sorted by full name.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Active support agents returned"),
            @ApiResponse(responseCode = "400", description = "Invalid page or size parameter")
    })
    @GetMapping
    public ResponseEntity<PageResponse<SupportAgentResponse>> getActiveAgents(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size){
        log.debug("List active agents request received. page: {}, size: {}", page, size);
        return ResponseEntity.ok(this.supportAgentService.getActiveAgents(page,size));
    }
}
