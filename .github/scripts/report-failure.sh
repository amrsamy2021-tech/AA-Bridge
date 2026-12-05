#!/usr/bin/env bash
# Turns the key lines of a failed Gradle log into check-run annotations, so the failure can be read
# from the PR's Checks tab (and the checks API) without opening the full job log.
log="${1:-gradle.log}"
[ -f "$log" ] || exit 0
enc() { sed -e 's/%/%25/g' -e 's/\r//g' | awk 'BEGIN{ORS="%0A"} {print}'; }
errors=$(grep -E '^e: |^w: .*error|FAILED|What went wrong|Could not|Execution failed|Exception|expected:|AssertionError|Lint found|> Task .* FAILED|not found|Unresolved' "$log" | grep -v '^\s*at ' | head -60)
[ -n "$errors" ] && echo "::error title=Gradle errors::$(printf '%s\n' "$errors" | cut -c1-400 | enc)"
# Warnings and task lines crowd out the cause, and annotations are cut at about 4 KB.
echo "::error title=Gradle log tail::$(grep -vE '^w: |^> Task ' "$log" | tail -40 | cut -c1-200 | enc)"
for f in $(ls app/build/test-results/*/TEST-*.xml 2>/dev/null); do
  if grep -q '<failure' "$f"; then
    msg=$(grep -A8 '<failure' "$f" | head -20 | cut -c1-300)
    echo "::error title=Test failure $(basename "$f")::$(printf '%s\n' "$msg" | enc)"
  fi
done | head -8
