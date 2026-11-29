import logging
import json
from google import genai
from google.genai import types
from app.core.config import settings
from app.models.expense_schema import ExpenseParseRequest, ExpenseParseResponse

logger = logging.getLogger(__name__)

SYSTEM_INSTRUCTION = """
You are a financial transaction extraction engine for the Life Mate personal finance app.
Extract structured details from casual user notes and automated bank/UPI SMS messages.

Rules:
- Set transaction_type to EXPENSE for a completed debit, INCOME for a completed credit, or NON_TRANSACTION when the message does not report a completed debit or credit.
- Treat OTPs, balance-only notices, offers, payment requests, and failed or pending transactions as NON_TRANSACTION.
- Never infer a transaction from an available balance or a failed/pending payment.
- For NON_TRANSACTION, do not invent financial details; set amount, currency, category, and merchant to null.
- For EXPENSE and INCOME, extract the exact numeric amount.
- Use the provided default currency unless another currency symbol/code is explicitly mentioned.
- Classify completed transactions into exactly one of the active categories supplied with the request.
- Use the exact spelling of the selected category; never invent or rename a category.
- Extract a clean, concise merchant or vendor name (e.g., "Swiggy", "Paradise Biryani", "Uber"). If no specific merchant is named, provide a short 1-3 word summary (e.g., "Office Lunch", "Fuel").
- Assign a confidence_score between 0.0 and 1.0 based on clarity of amount and merchant.
"""


class GeminiParserService:
    def __init__(self) -> None:
        self.client = genai.Client(
            api_key=settings.gemini_api_key,
            http_options=types.HttpOptions(timeout=30000),  # 30-second timeout
        )

    def parse_expense(self, request: ExpenseParseRequest) -> ExpenseParseResponse:
        prompt = (
            f"Default Currency: {request.currency}\n"
            f"Active Categories (choose exactly one for a completed transaction): "
            f"{json.dumps(request.categories, ensure_ascii=False)}\n"
            f"Transaction Text: {request.raw_text}"
        )

        logger.info("Sending transaction parse request to Gemini model: %s", settings.gemini_model)

        response = self.client.models.generate_content(
            model=settings.gemini_model,
            contents=prompt,
            config=types.GenerateContentConfig(
                system_instruction=SYSTEM_INSTRUCTION,
                response_mime_type="application/json",
                response_schema=ExpenseParseResponse,
                temperature=0.1,
                automatic_function_calling=types.AutomaticFunctionCallingConfig(
                    disable=True
                ),
            ),
        )

        parsed = (
            response.parsed
            if response.parsed is not None
            else ExpenseParseResponse.model_validate_json(response.text)
        )
        if parsed.transaction_type != "NON_TRANSACTION":
            allowed_categories = {
                category.casefold(): category for category in request.categories
            }
            canonical_category = (
                allowed_categories.get(parsed.category.strip().casefold())
                if parsed.category is not None
                else None
            )
            if canonical_category is None:
                raise ValueError("Model returned a category not supplied with the request")
            parsed.category = canonical_category
        return parsed