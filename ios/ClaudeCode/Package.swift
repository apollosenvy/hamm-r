// swift-tools-version: 5.9

import PackageDescription

let package = Package(
    name: "ClaudeCode",
    platforms: [
        .iOS(.v16),
        .macOS(.v13)
    ],
    products: [
        .library(
            name: "ClaudeCodeCore",
            targets: ["ClaudeCodeCore"]
        ),
        .library(
            name: "ClaudeCodeUI",
            targets: ["ClaudeCodeUI"]
        )
    ],
    dependencies: [
        .package(
            url: "https://github.com/apple/swift-markdown.git",
            from: "0.4.0"
        )
    ],
    targets: [
        .target(
            name: "ClaudeCodeCore",
            dependencies: [],
            path: "Sources/ClaudeCodeCore"
        ),
        .target(
            name: "ClaudeCodeUI",
            dependencies: [
                "ClaudeCodeCore",
                .product(name: "Markdown", package: "swift-markdown")
            ],
            path: "Sources/ClaudeCodeUI"
        ),
        .testTarget(
            name: "ClaudeCodeCoreTests",
            dependencies: ["ClaudeCodeCore"],
            path: "Tests/ClaudeCodeCoreTests"
        )
    ]
)
