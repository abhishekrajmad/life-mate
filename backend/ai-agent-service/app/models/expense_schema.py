from typing import Literal
from pydantic import BaseModel, Field, field_validator, model_validator

DEFAULT_CATEGORIES = [
    "Food & Dining",
    "Groceries",
    "Transport",
    "Utilities & Bills",
    "Shopping",
    "Entertainment",
    "Health & Fitness",
    "Other",
]
TransactionType = Literal["EXPENSE", "INCOME", "NON_TRANSACTION"]


class ExpenseParseRequest(BaseModel):
    raw_text: str = Field(
        ...,
        min_length=2,
        max_length=1000,
        description="Unstructured manual expense note or raw bank SMS body",
        examples=["Spent 450 rupees on lunch at Paradise Biryani"],
    )
    currency: str = Field(
        default="INR",
        max_length=10,
        description="Default currency code if not explicitly stated in text",
    )
    categories: list[str] = Field(
        default_factory=lambda: DEFAULT_CATEGORIES.copy(),
        min_length=1,
        max_length=100,
        description="The user's active categories available for classification",
    )

    @field_validator("categories")
    @classmethod
    def validate_categories(cls, categories: list[str]) -> list[str]:
        normalized = [category.strip() for category in categories]
        if any(not category or len(category) > 50 for category in normalized):
            raise ValueError("Categories must contain between 1 and 50 characters")
        if len({category.casefold() for category in normalized}) != len(normalized):
            raise ValueError("Categories must be unique")
        return normalized


class ExpenseParseResponse(BaseModel):
    transaction_type: TransactionType = Field(
        default="EXPENSE",
        description="Expense for a debit, income for a credit, or non-transaction",
    )
    amount: float | None = Field(default=None, description="Extracted numeric transaction amount")
    currency: str | None = Field(default=None, description="3-letter currency code such as INR or USD")
    category: str | None = Field(
        default=None,
        max_length=50,
        description="Mapped category chosen from the request's active categories",
    )
    merchant: str | None = Field(default=None, description="Merchant, vendor, or short description")
    confidence_score: float = Field(
        ..., description="Model confidence score between 0.0 and 1.0"
    )

    @model_validator(mode="after")
    def validate_transaction_details(self) -> "ExpenseParseResponse":
        if self.transaction_type != "NON_TRANSACTION":
            if self.amount is None or self.amount <= 0:
                raise ValueError("Amount must be greater than 0 for a transaction")
            if self.category is None or not self.category.strip():
                raise ValueError("Category is required for a transaction")
        return self

    @field_validator("confidence_score")
    @classmethod
    def validate_confidence_range(cls, v: float) -> float:
        if not 0.0 <= v <= 1.0:
            raise ValueError("Confidence score must be between 0.0 and 1.0")
        return v

    @field_validator("currency")
    @classmethod
    def validate_currency(cls, v: str | None) -> str | None:
        if v is None:
            return v
        normalized = v.strip().upper()
        if normalized != "INR":
            raise ValueError("Ledger supports INR only")
        return normalized