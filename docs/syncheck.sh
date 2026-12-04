#!/bin/bash
# usage: syncheck.sh file.kt [more.kt]  -> prints only SYNTAX-level errors (parse errors), ignoring unresolved refs
L=/opt/gradle/lib
CP=$L/kotlin-compiler-embeddable-2.0.21.jar:$L/kotlin-stdlib-2.0.21.jar:$L/kotlin-reflect-1.6.10.jar:$L/kotlin-script-runtime-2.0.21.jar:$L/kotlin-daemon-embeddable-2.0.21.jar:$L/trove4j-1.0.20200330.jar:$L/annotations-24.0.1.jar:$L/kotlinx-coroutines-core-jvm-1.6.4.jar
OUT=$(mktemp -d)
java -cp "$CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -cp $L/kotlin-stdlib-2.0.21.jar -d $OUT "$@" 2>&1 | grep -E "error:" | grep -iE "syntax error|redeclaration|conflicting declarations" | head -40
rm -rf $OUT
