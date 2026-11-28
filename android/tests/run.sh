#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")/.."
mkdir -p out/tests
javac --release 11 -d out/tests RouterConversation.java RouterProtocol.java tests/RouterConversationTest.java tests/RouterProtocolTest.java
java -cp out/tests se.calz.trepart.RouterConversationTest
java -cp out/tests se.calz.trepart.RouterProtocolTest
