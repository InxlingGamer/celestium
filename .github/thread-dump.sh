#!/usr/bin/env bash
# Waits, then saves what every Java thread is doing. Runs next to the in-game tests: if the game freezes, the files show where.
# Usage: thread-dump.sh <seconds to wait> <folder>
sleep "$1"
mkdir -p "$2"
jps -lm > "$2/processes.txt" 2>&1
for round in 1 2 3; do
  for pid in $(jps -q); do
    file="$2/$pid-$round.txt"
    if ! timeout 30 jstack -l "$pid" > "$file" 2>&1; then
      # A program that does not answer any more can still be read from outside.
      timeout 120 sudo "$(dirname "$(command -v jstack)")/jhsdb" jstack --pid "$pid" >> "$file" 2>&1
    fi
  done
  sleep 10
done
