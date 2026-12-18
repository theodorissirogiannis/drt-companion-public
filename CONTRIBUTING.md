# Contributing

Thank you for your interest in DRT Companion.

## Pull requests are not accepted

DRT Companion is developed in a private repository, and each release is copied here as one commit. A pull request on
this repository could not be merged, because the next release would overwrite it. Please do not open one.

If you have a fix or an idea, open an issue instead. If the change is accepted, the maintainer builds it in the private
repository, credits you with `Co-authored-by`, and it reaches this repository with the next release.

## Bug reports and ideas

Use [Issues](https://github.com/theodorissirogiannis/drt-companion-public/issues). The forms ask for what helps most:

- the mod version, Minecraft version and Fabric Loader version;
- what you did, what you expected and what happened;
- `logs/latest.log` from your `.minecraft` folder, when the game crashed or the mod printed an error.

Before you attach a log or a file from `.minecraft/drt-companion`, remove chat lines and player names you do not want to
share. Problems with the Dungeon Realms server itself are for the server's own support, not this repository.

## Building from source

You need JDK 25.

```
./gradlew build
```

The jar is written to `build/libs/`. `./gradlew spotlessApply` formats the code (palantir-java-format, 120 columns), and
`build` fails on unformatted code. `./gradlew runClient` starts a development client.

Fork the repository to read or change the code for yourself, as the [licence](LICENSE) allows.
