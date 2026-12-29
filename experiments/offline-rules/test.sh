#!/usr/bin/env bash
set -euo pipefail
out=$(mktemp -d)
javac -encoding UTF-8 --release 17 -Xlint:all -Werror -d "$out" Rules.java Check.java
java -cp "$out" dev.modkit.offline.Check "$out/profile" create
sha256sum "$out/profile" > "$out/hash"
java -cp "$out" dev.modkit.offline.Check "$out/profile" restart
sha256sum -c "$out/hash"
javac -encoding UTF-8 --release 17 -Xlint:all -Werror -cp "$out" -d "$out" ../slots/Schema.java Arena.java ArenaCheck.java Match.java MatchCheck.java
java -cp "$out" dev.modkit.offline.ArenaCheck
java -cp "$out" dev.modkit.offline.MatchCheck
