---
name: gradle-verify-and-commit
description: Run Java 21 Gradle verification gates and create compliant single-line Conventional Commits.
---

# Gradle Verify and Commit Skill

## Verification Gate
Always set Java 21 before invoking Gradle:
```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
./gradlew assembleDebug testDebugUnitTest
```
When UI or design system files changed, also run:
```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
./gradlew recordRoborazziDebug
```

## Commit Rules
1. Inspect `git status` and `git diff --stat` to ensure no unintended files (`local.properties`, temporary outputs, build artifacts) are staged.
2. Format commit message strictly as a **single line** (<= 72 chars):
   `type(scope): short imperative summary`
   Examples:
   - `chore(repo): bootstrap git and agent skills`
   - `feat(scaffold): initialize multi-module android project and core foundation`
   - `feat(hydration): implement dynamic hydration goal calculator and logger`
3. NEVER include:
   - Multi-line commit bodies
   - Bulleted lists
   - `Co-Authored-By:` or any AI attribution trailers
4. Verify with `git log -1 --format="%B"` that the commit message is strictly one clean line.
