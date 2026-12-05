"""Wire format. Mirrors docs/BACKEND_CONTRACT.md and the Android DTOs."""
from typing import Annotated, Literal

from pydantic import BaseModel, ConfigDict, Field, StringConstraints

Short = Annotated[str, StringConstraints(strip_whitespace=True, max_length=60)]
Medium = Annotated[str, StringConstraints(strip_whitespace=True, max_length=300)]

Style = Literal["professional", "technical", "insightful", "conversational", "question"]
ALL_STYLES: list[str] = ["professional", "technical", "insightful", "conversational", "question"]


class _Base(BaseModel):
    model_config = ConfigDict(extra="ignore")


class Post(_Base):
    author: Annotated[str, StringConstraints(strip_whitespace=True, max_length=80)] = ""
    text: Annotated[str, StringConstraints(strip_whitespace=True, min_length=20, max_length=3000)]
    hashtags: list[Short] = Field(default_factory=list, max_length=10)
    techTerms: list[Short] = Field(default_factory=list, max_length=12)


class Project(_Base):
    name: Short
    description: Medium = ""


class Experience(_Base):
    role: Short
    company: Short = ""
    summary: Medium = ""


class Education(_Base):
    degree: Short
    institution: Short = ""


class Profile(_Base):
    fullName: Short = ""
    headline: Medium = ""
    about: Annotated[str, StringConstraints(strip_whitespace=True, max_length=600)] = ""
    skills: list[Short] = Field(default_factory=list, max_length=25)
    programmingLanguages: list[Short] = Field(default_factory=list, max_length=25)
    frameworks: list[Short] = Field(default_factory=list, max_length=25)
    technologies: list[Short] = Field(default_factory=list, max_length=25)
    interests: list[Short] = Field(default_factory=list, max_length=25)
    projects: list[Project] = Field(default_factory=list, max_length=6)
    experience: list[Experience] = Field(default_factory=list, max_length=5)
    education: list[Education] = Field(default_factory=list, max_length=3)


class Preferences(_Base):
    language: Literal["en", "hi", "hinglish"] = "en"
    tone: Literal["professional", "friendly", "confident", "humble", "enthusiastic", "analytical"] = "professional"
    expertise: Literal["beginner", "intermediate", "advanced", "expert"] = "intermediate"
    formality: Literal["casual", "balanced", "formal"] = "balanced"
    length: Literal["short", "medium", "long"] = "medium"
    personality: Annotated[str, StringConstraints(strip_whitespace=True, max_length=200)] = ""


class GenerateRequest(_Base):
    post: Post
    profile: Profile | None = None
    preferences: Preferences = Field(default_factory=Preferences)
    styles: list[Style] = Field(default_factory=lambda: list(ALL_STYLES), min_length=1, max_length=5)
    # Accepted for compatibility but deliberately ignored: guardrails are server-side only,
    # so a modified client can't weaken them.
    rules: list[str] = Field(default_factory=list, max_length=20)


class RegenerateRequest(_Base):
    post: Post
    profile: Profile | None = None
    preferences: Preferences = Field(default_factory=Preferences)
    style: Style
    action: Literal["regenerate", "shorten", "expand", "change_tone"]
    tone: Literal["professional", "friendly", "confident", "humble", "enthusiastic", "analytical"] | None = None
    currentComment: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=1500)]
    rules: list[str] = Field(default_factory=list, max_length=20)


class Analysis(BaseModel):
    summary: str = ""
    topic: str = ""
    intent: str = ""
    keywords: list[str] = Field(default_factory=list)


class Comment(BaseModel):
    style: Style
    text: str


class GenerateResponse(BaseModel):
    analysis: Analysis
    comments: list[Comment]


class RegenerateResponse(BaseModel):
    comment: Comment
