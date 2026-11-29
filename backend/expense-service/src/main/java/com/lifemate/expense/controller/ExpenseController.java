package com.lifemate.expense.controller;

import com.lifemate.expense.config.RequestHeaders;
import com.lifemate.expense.dto.*;
import com.lifemate.expense.service.ExpenseService;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/expenses")
@RequiredArgsConstructor
@Tag(name = "Transactions", description = "Create, query, update, and delete ledger transactions.")
public class ExpenseController {

    private final ExpenseService expenseService;

    @PostMapping
    @Operation(summary = "Create a ledger transaction")
    @ApiResponse(responseCode = "201", description = "Transaction created")
    public ResponseEntity<ExpenseResponseDTO> createExpense(
            @RequestHeader(RequestHeaders.AUTHENTICATED_USER) String userId,
            @Valid @RequestBody ExpenseRequestDTO request) {
        ExpenseResponseDTO created = expenseService.createExpense(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/parse")
    @Operation(summary = "Parse transaction text and save the resulting transaction")
    @ApiResponse(responseCode = "201", description = "Transaction parsed and created")
    @ApiResponse(
            responseCode = "422",
            description = "The input does not represent a completed transaction",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(
            responseCode = "503",
            description = "AI parsing is unavailable; retry with manual transaction details",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponseDTO.class)))
    public ResponseEntity<ExpenseResponseDTO> createFromNaturalLanguage(
            @RequestHeader(RequestHeaders.AUTHENTICATED_USER) String userId,
            @Valid @RequestBody NaturalLanguageExpenseRequestDTO request) {
        ExpenseResponseDTO created = expenseService.createFromNaturalLanguage(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/webhook/sms")
    @Operation(
            summary = "Ingest a bank SMS transaction",
            description = "Requires the dedicated webhook token; it does not use Firebase bearer authentication.",
            security = @SecurityRequirement(name = "smsWebhookToken"))
    @ApiResponse(responseCode = "201", description = "Transaction created from the SMS")
    @ApiResponse(
            responseCode = "422",
            description = "The SMS does not represent a completed transaction",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(
            responseCode = "503",
            description = "AI parsing is unavailable; retry with manual transaction details",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponseDTO.class)))
    public ResponseEntity<ExpenseResponseDTO> receiveSmsWebhook(
            @RequestHeader(RequestHeaders.AUTHENTICATED_USER) String userId,
            @Valid @RequestBody SmsWebhookRequestDTO request) {
        ExpenseResponseDTO created = expenseService.processSmsWebhook(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    @Operation(summary = "List the authenticated user's transactions")
    public ResponseEntity<List<ExpenseResponseDTO>> getAllExpenses(
            @RequestHeader(RequestHeaders.AUTHENTICATED_USER) String userId) {
        List<ExpenseResponseDTO> expenses = expenseService.getAllExpenses(userId);
        return ResponseEntity.ok(expenses);
    }

    @GetMapping("/{transactionId}")
    @Operation(summary = "Get a transaction by ID")
    public ExpenseResponseDTO getExpense(
            @RequestHeader(RequestHeaders.AUTHENTICATED_USER) String userId,
            @PathVariable Long transactionId) {
        return expenseService.getExpense(userId, transactionId);
    }

    @PutMapping("/{transactionId}")
    @Operation(summary = "Replace a transaction and apply its balance changes")
    public ExpenseResponseDTO updateExpense(
            @PathVariable Long transactionId,
            @RequestHeader(RequestHeaders.AUTHENTICATED_USER) String userId,
            @Valid @RequestBody ExpenseRequestDTO request) {
        return expenseService.updateExpense(userId, transactionId, request);
    }

    @DeleteMapping("/{transactionId}")
    @Operation(summary = "Delete a transaction and reverse its balance effect")
    @ApiResponse(responseCode = "204", description = "Transaction deleted")
    public ResponseEntity<Void> deleteExpense(
            @RequestHeader(RequestHeaders.AUTHENTICATED_USER) String userId,
            @PathVariable Long transactionId) {
        expenseService.deleteExpense(userId, transactionId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/webhook/sms", consumes = org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    @Hidden
    public ResponseEntity<ExpenseResponseDTO> ingestSmsForm(
            @RequestHeader(RequestHeaders.AUTHENTICATED_USER) String userId,
            @RequestParam("sender") String sender,
            @RequestParam("body") String body) {
        SmsWebhookRequestDTO request = new SmsWebhookRequestDTO();
        request.setSender(sender);
        request.setBody(body);
        return ResponseEntity.status(HttpStatus.CREATED).body(expenseService.processSmsWebhook(userId, request));
    }
}
