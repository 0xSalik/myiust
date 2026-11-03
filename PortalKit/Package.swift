// swift-tools-version: 6.0
import PackageDescription

let package = Package(
    name: "PortalKit",
    defaultLocalization: "en",
    platforms: [
        .iOS(.v17),
        .macOS(.v14)
    ],
    products: [
        .library(name: "PortalKit", targets: ["PortalKit"])
    ],
    dependencies: [
        .package(url: "https://github.com/scinfu/SwiftSoup.git", from: "2.7.0")
    ],
    targets: [
        .target(
            name: "PortalKit",
            dependencies: ["SwiftSoup"]
        ),
        .testTarget(
            name: "PortalKitTests",
            dependencies: ["PortalKit"]
        )
    ],
    swiftLanguageModes: [.v5]
)
