# Project-specific R8 rules. The AndroidX libraries ship their own consumer rules.

# commons-suncalc marks nullability with SpotBugs annotations, which are compile-time only.
-dontwarn edu.umd.cs.findbugs.annotations.**
