#!/bin/bash
# run.sh mode port seed level-type : one headless server, about a minute
D=runs/$1$2; rm -rf $D; mkdir -p $D; echo eula=true > $D/eula.txt
printf "server-port=$2\nonline-mode=false\nlevel-seed=$3\nlevel-type=$4\nview-distance=6\nsimulation-distance=6\nspawn-protection=0\nmax-tick-time=-1\nserver-ip=127.0.0.1\n" > $D/server.properties
ROOT=$(pwd -W); cd $D
timeout 170 java -Xmx2500M -Dprobe=none $PROBE -Dfabric.dli.config=$ROOT/.gradle/loom-cache/launch.cfg -Dfabric.dli.env=server -Dfabric.dli.main=net.fabricmc.loader.impl.launch.knot.KnotServer @$ROOT/cp.arg net.fabricmc.devlaunchinjector.Main nogui > out.log 2>&1 < /dev/null
