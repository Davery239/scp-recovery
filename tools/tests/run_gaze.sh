#!/bin/sh
# Run from mod/: sh tools/tests/run_gaze.sh  (needs no build: the look rule is plain Java)
export MSYS2_ARG_CONV_EXCL="*"
rm -rf tools/tests/out/gaze; mkdir -p tools/tests/out/gaze
javac -encoding utf-8 -d tools/tests/out/gaze src/main/java/com/daver/scp/mission/Gaze.java tools/tests/GazeTest.java && java -cp tools/tests/out/gaze GazeTest
