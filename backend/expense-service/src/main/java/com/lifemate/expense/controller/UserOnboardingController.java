package com.lifemate.expense.controller;

import com.lifemate.expense.config.RequestHeaders;
import com.lifemate.expense.dto.PlanningSettingsResponseDTO;
import com.lifemate.expense.dto.PlanningSettingsUpdateDTO;
import com.lifemate.expense.service.UserOnboardingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/onboarding")
@RequiredArgsConstructor
public class UserOnboardingController {

    private final UserOnboardingService userOnboardingService;

    @PostMapping("/bootstrap")
    public ResponseEntity<Void> bootstrap(
            @RequestHeader(RequestHeaders.AUTHENTICATED_USER) String authenticatedUserId) {
        userOnboardingService.bootstrap(authenticatedUserId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/settings")
    public PlanningSettingsResponseDTO getSettings(
            @RequestHeader(RequestHeaders.AUTHENTICATED_USER) String authenticatedUserId) {
        return userOnboardingService.getSettings(authenticatedUserId);
    }

    @PutMapping("/settings")
    public PlanningSettingsResponseDTO updateSettings(
            @RequestHeader(RequestHeaders.AUTHENTICATED_USER) String authenticatedUserId,
            @Valid @RequestBody PlanningSettingsUpdateDTO request) {
        return userOnboardingService.updateSettings(authenticatedUserId, request);
    }

    @PostMapping("/settings/skip")
    public ResponseEntity<Void> skipSettings(
            @RequestHeader(RequestHeaders.AUTHENTICATED_USER) String authenticatedUserId) {
        userOnboardingService.skipSettings(authenticatedUserId);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
