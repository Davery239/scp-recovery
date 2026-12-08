#!/usr/bin/env bash
# Menu demo video helper.
#   tools/menu_video.sh arm    -> switch the self-running menu demo on for the next game launch (clears old frames)
#   tools/menu_video.sh wait   -> wait for the demo to start and the game to close itself
#   tools/menu_video.sh encode OUT.mp4 -> turn the saved frames into a video (real timing kept)
P="/c/Users/dav20/AppData/Roaming/ModrinthApp/profiles/SCP Dev 1.20.1"
case "$1" in
  arm) rm -rf "$P/scp_demo_frames"; echo run > "$P/scp_menu_demo.txt"; echo armed ;;
  wait)
    for i in $(seq 1 60); do sleep 5; [ -f "$P/scp_menu_demo.txt" ] || break; done
    for i in $(seq 1 40); do sleep 5; tasklist | grep -qi javaw || break; done
    echo "frames: $(ls "$P/scp_demo_frames" | wc -l)" ;;
  encode)
    cd "$P/scp_demo_frames" || exit 1
    ls f_*.png | awk -F'[_.]' 'NR>1{printf "file %s\nduration %.3f\n", prev, ($2-pt)/1000} {prev=$0; pt=$2+0} END{printf "file %s\nduration 0.04\nfile %s\n", prev, prev}' > list.txt
    ffmpeg -y -v error -f concat -safe 0 -i list.txt -vf "fps=30,format=yuv420p" -c:v libx264 -crf 20 -movflags +faststart "$2"
    ffprobe -v error -show_entries format=duration -of csv=p=0 "$2" ;;
esac
