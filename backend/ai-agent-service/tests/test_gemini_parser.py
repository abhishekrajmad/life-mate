import os
import unittest
from types import SimpleNamespace
from unittest.mock import Mock

os.environ.setdefault("GEMINI_API_KEY", "unit-test-placeholder")

from app.models.expense_schema import ExpenseParseRequest, ExpenseParseResponse
from app.services.gemini_parser import GeminiParserService


class GeminiParserServiceTest(unittest.TestCase):
    def create_service(self, parsed_response):
        service = object.__new__(GeminiParserService)
        service.client = SimpleNamespace(
            models=SimpleNamespace(
                generate_content=Mock(
                    return_value=SimpleNamespace(parsed=parsed_response, text="")
                )
            )
        )
        return service

    def test_normalizes_model_category_to_an_active_category(self):
        service = self.create_service(
            ExpenseParseResponse(
                transaction_type="EXPENSE",
                amount=45,
                category="weekend hiking",
                confidence_score=0.9,
            )
        )

        parsed = service.parse_expense(
            ExpenseParseRequest(
                raw_text="Spent 45 on hiking",
                categories=["Weekend Hiking"],
            )
        )

        self.assertEqual("Weekend Hiking", parsed.category)

    def test_rejects_a_category_not_supplied_with_the_request(self):
        service = self.create_service(
            ExpenseParseResponse(
                transaction_type="EXPENSE",
                amount=45,
                category="Travel",
                confidence_score=0.9,
            )
        )

        with self.assertRaisesRegex(ValueError, "not supplied"):
            service.parse_expense(
                ExpenseParseRequest(
                    raw_text="Spent 45 on hiking",
                    categories=["Weekend Hiking"],
                )
            )
