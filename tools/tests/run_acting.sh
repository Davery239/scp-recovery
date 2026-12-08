#!/bin/sh
# Run from mod/: sh tools/tests/run_acting.sh
G=$(find /c/Users/dav20/.gradle -name 'gson-2.10.1.jar' | head -1); G=$(cygpath -m "$G"); export MSYS2_ARG_CONV_EXCL="*"
rm -rf tools/tests/out/acting; mkdir -p tools/tests/out/acting
javac -encoding utf-8 -d tools/tests/out/acting -cp "$G" $(ls src/main/java/com/daver/scp/acting/*.java src/main/java/com/daver/scp/film/*.java) tools/tests/ActingTest.java tools/tests/FilmTest.java && java -Dstdout.encoding=utf-8 -cp "tools/tests/out/acting;src/main/resources;$G" ${1:-ActingTest}
