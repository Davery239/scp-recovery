#!/bin/sh
# Run from mod/ after a build (it tests the built classes): sh tools/tests/run_talk.sh
G=$(find /c/Users/dav20/.gradle -name 'gson-2.10.1.jar' | head -1); G=$(cygpath -m "$G"); export MSYS2_ARG_CONV_EXCL="*"
rm -rf tools/tests/out/talk; mkdir -p tools/tests/out/talk
javac -encoding utf-8 -d tools/tests/out/talk -cp "build/classes/java/main;$G" tools/tests/TalkTest.java && java -cp "tools/tests/out/talk;build/classes/java/main;$G" TalkTest
