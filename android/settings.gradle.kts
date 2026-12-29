pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "apper"
include(":felles", ":verktoy", ":sovn", ":notater", ":avganger", ":butikk", ":utklipp", ":vaer", ":sms", ":stille", ":pass", ":tall", ":digipost", ":attester", ":tur", ":flo", ":telefon", ":chat", ":pc", ":logg", ":kamera", ":waddle", ":propper", ":hoyttalere", ":koder", ":nett", ":kalkulator", ":galleri", ":pdf", ":hjem", ":kontakter")
