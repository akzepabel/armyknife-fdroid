// Exact real arithmetic from AOSP: the constructive reals of external/crcalc (com.hp.creals) and
// UnifiedReal/BoundedRational from the retired ExactCalculator app (com.android.calculator2), as of
// its last commit 7265aa3a (2018). Apache 2.0 plus SGI's notice: app/src/main/assets/licenses/crcalc.txt (shown in Settings › Licences).
// Local changes are marked "ArmyKnife:" in the sources.
plugins {
    `java-library`
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
