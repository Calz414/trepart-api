#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")/.."
mkdir -p out/test-deps out/provider-tests
json_jar=${JSON_JAR:-out/test-deps/json-20240303.jar}
json_sha256="3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed"
if [[ ! -f "$json_jar" ]]; then
 curl -fsSL --max-time 20 https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar -o "$json_jar"
fi
if [[ -z "${JSON_JAR:-}" ]]; then
 echo "${json_sha256}  ${json_jar}" | sha256sum -c - >/dev/null
fi
javac --release 11 -cp "$json_jar" -d out/provider-tests RouterProtocol.java RouterConversation.java PanelProtocol.java ChatProvider.java ProviderApi.java TextAttachments.java HistoryRecovery.java tests/PanelProtocolTest.java tests/HistoryRecoveryTest.java tests/ProviderApiTest.java tests/TextAttachmentsTest.java
java -cp "out/provider-tests:$json_jar" se.calz.trepart.ProviderApiTest
java -cp "out/provider-tests:$json_jar" se.calz.trepart.TextAttachmentsTest

java -cp "out/provider-tests:$json_jar" se.calz.trepart.HistoryRecoveryTest

java -cp "out/provider-tests:$json_jar" se.calz.trepart.PanelProtocolTest
