package com.lifemate.expense.controller;

import com.lifemate.expense.config.OpenApiConfiguration;
import com.lifemate.expense.repository.AccountRepository;
import com.lifemate.expense.repository.CategoryRepository;
import com.lifemate.expense.repository.TransactionRepository;
import com.lifemate.expense.repository.UserProfileRepository;
import com.lifemate.expense.service.AccountService;
import com.lifemate.expense.service.BudgetAlertReceiptService;
import com.lifemate.expense.service.CategoryBudgetService;
import com.lifemate.expense.service.ExpenseService;
import com.lifemate.expense.service.UserOnboardingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springdoc.core.configuration.SpringDocConfiguration;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.webmvc.core.configuration.SpringDocWebMvcConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        AccountController.class,
        CategoryBudgetController.class,
        DashboardController.class,
        ExpenseController.class,
        UserOnboardingController.class,
        BudgetAlertReceiptController.class
})
@ImportAutoConfiguration({
        SpringDocConfiguration.class,
        SpringDocConfigProperties.class,
        SpringDocWebMvcConfiguration.class
})
@Import(OpenApiConfiguration.class)
class OpenApiDocumentationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AccountService accountService;

    @MockBean
    private ExpenseService expenseService;

    @MockBean
    private BudgetAlertReceiptService budgetAlertReceiptService;

    @MockBean
    private CategoryBudgetService categoryBudgetService;

    @MockBean
    private UserOnboardingService userOnboardingService;

    @MockBean
    private AccountRepository accountRepository;

    @MockBean
    private CategoryRepository categoryRepository;

    @MockBean
    private TransactionRepository transactionRepository;

    @MockBean
    private UserProfileRepository userProfileRepository;

    @Test
    void documentsPublicRoutesAndTheirGatewayAuthentication() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Life Mate API"))
                .andExpect(jsonPath("$.servers[0].url").value("/"))
                .andExpect(jsonPath("$.components.securitySchemes.firebaseBearer.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.smsWebhookToken.name").value("X-Webhook-Token"))
                .andExpect(jsonPath("$.security[0].firebaseBearer").exists())
                .andExpect(jsonPath("$.paths['/api/v1/accounts'].post.responses['400'].content['application/json'].schema.properties.message")
                        .exists())
                .andExpect(jsonPath("$.paths['/api/v1/accounts'].get.responses['401'].description")
                        .value("Authentication failed at the API gateway."))
                .andExpect(jsonPath("$.paths['/api/v1/accounts'].get.responses['429'].description")
                        .value("The API gateway rate limit was exceeded."))
                .andExpect(jsonPath("$.paths['/api/v1/accounts/{id}'].get.responses['404']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/accounts/{id}'].delete.responses['409']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/expenses'].post.requestBody.content['application/json'].schema")
                        .exists())
                .andExpect(jsonPath("$.components.schemas.ExpenseRequestDTO.required", hasItem("amount")))
                .andExpect(jsonPath("$.components.schemas.ExpenseRequestDTO.properties.transactionType.pattern").exists())
                .andExpect(jsonPath("$.paths['/api/v1/expenses/webhook/sms'].post.security[0].smsWebhookToken").exists())
                .andExpect(jsonPath("$.paths['/api/v1/expenses/webhook/sms'].post.requestBody.content['application/json']")
                        .exists())
                .andExpect(jsonPath("$.paths['/api/v1/expenses/webhook/sms'].post.requestBody.content['application/x-www-form-urlencoded']")
                        .doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/expenses/parse'].post.responses['422'].content['application/json'].schema['$ref']")
                        .exists())
                .andExpect(jsonPath("$.paths['/api/v1/expenses/parse'].post.responses['503'].content['application/json'].schema['$ref']")
                        .exists())
                .andExpect(jsonPath("$.paths['/api/v1/dashboard/summary'].get.summary").exists())
                .andExpect(jsonPath("$.paths['/api/v1/categories/{categoryId}/budget-status'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/onboarding/settings'].put.requestBody").exists())
                .andExpect(jsonPath("$.components.schemas.AccountCreateRequestDTO.properties.userId").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.AccountUpdateRequestDTO.properties.userId").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.AccountUpdateRequestDTO.properties.balance").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/budget-alerts']").doesNotExist())
                .andExpect(content().string(not(containsString("X-Authenticated-User"))));
    }
}
