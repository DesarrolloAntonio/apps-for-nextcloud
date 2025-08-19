# Nextcloud Apps Suite

A comprehensive Android client for Nextcloud services built with Kotlin Multiplatform Mobile (KMM) and Compose Multiplatform. This suite provides native mobile experiences for multiple Nextcloud apps including Deck, Bookmarks, Notes, and more.

## 🌟 Features

- **Multi-App Integration**: Access Deck, Bookmarks, Notes, and other Nextcloud services from one app
- **Native Experience**: Built with Compose for smooth, native performance
- **Offline Support**: Access your data even without network connectivity
- **Material 3 Design**: Modern UI following latest Material Design guidelines
- **Dark Mode**: Comfortable viewing in all lighting conditions
- **Share Integration**: Save bookmarks from any app via Android share sheet

## 🏗️ Architecture

The project implements **Clean Architecture** combined with modular design principles, following the exact pattern from [AdventureLog-Client](https://github.com/DesarrolloAntonio/AdventureLog-Client).

### Architecture Principles

- **Separation of Concerns**: Each layer has distinct responsibilities
- **Dependency Rule**: Dependencies point inward (inner layers know nothing about outer layers)
- **Testability**: Business logic isolated from UI and frameworks
- **Modularity**: Feature-based modules with clear boundaries

### Project Structure

```
NextcloudApps/
├── composeApp/          # Main application entry point
│
├── core/                # Shared core modules
│   ├── common/          # Common utilities, extensions, base classes
│   ├── data/            # Repository implementations
│   ├── designsystem/    # Design system components and theming
│   ├── domain/          # Business logic and use cases
│   ├── model/           # Domain models and data classes
│   ├── network/         # Network communication (Ktor)
│   ├── permissions/     # Permission handling
│   └── ui/              # Core UI utilities
│
└── feature/             # Feature modules
    ├── auth/            # Authentication
    ├── bookmarks/       # Bookmarks app
    ├── deck/            # Deck (Kanban boards)
    ├── home/            # Home screen and app switcher
    ├── login/           # Login flow
    ├── notes/           # Notes app
    ├── settings/        # Application settings
    └── ui/              # Shared UI components
```

### Architecture Layers

1. **Presentation Layer (UI)**
   - Compose UI components
   - ViewModels with UI State
   - Screen navigation

2. **Domain Layer**
   - Use Cases
   - Domain Models
   - Repository Interfaces

3. **Data Layer**
   - Repository Implementations
   - Remote/Local Data Sources
   - Data Models & Mappers

## 🛠️ Tech Stack

### UI Framework
- [Compose Multiplatform](https://www.jetbrains.com/lp/compose-multiplatform/): UI toolkit
- [Material 3](https://m3.material.io/): Latest Material Design components
- [Coil](https://coil-kt.github.io/coil/): Image loading library

### Architecture & Navigation
- [Compose Navigation](https://developer.android.com/jetpack/compose/navigation): Navigation component
- [Lifecycle Components](https://developer.android.com/jetpack/androidx/releases/lifecycle): ViewModels

### Dependency Injection
- [Koin](https://insert-koin.io/): Lightweight dependency injection framework

### Async & Reactive
- [Kotlin Coroutines](https://kotlinlang.org/docs/coroutines-overview.html): Asynchronous programming
- [Kotlin Flow](https://kotlinlang.org/docs/flow.html): Reactive streams

### Networking
- [Ktor](https://ktor.io/): Multiplatform HTTP client
- [Kotlinx Serialization](https://github.com/Kotlin/kotlinx.serialization): JSON serialization

### Additional Libraries
- [JSoup](https://jsoup.org/): HTML parsing for bookmark metadata
- [Browser](https://developer.android.com/jetpack/androidx/releases/browser): Chrome Custom Tabs

## 📱 Supported Nextcloud Apps

### ✅ Available
- **Deck**: Kanban board for project management
- **Bookmarks**: Save and organize web bookmarks
- **Notes**: Markdown notes with categories

### 🚧 Coming Soon
- **Tasks**: Task management
- **Calendar**: Events and appointments
- **Files**: File browser
- **Photos**: Photo gallery
- **Talk**: Chat and video calls

## 🚀 Getting Started

### Prerequisites

- Android Studio Hedgehog or newer
- JDK 11+
- Kotlin 2.0.0+
- Nextcloud server with required apps installed

### Installation

1. Clone the repository
```bash
git clone https://github.com/yourusername/NextcloudApps.git
cd NextcloudApps
```

2. Open in Android Studio and sync the project

3. Configure your Nextcloud server details in local.properties:
```properties
nextcloud.url=https://your-nextcloud-server.com
```

4. Run the app on an Android device or emulator

## 🧪 Testing

```bash
# Run all tests
./gradlew test

# Run specific module tests
./gradlew :core:domain:test
./gradlew :feature:bookmarks:test
```

## 🔧 Configuration

### Share Sheet Integration (Bookmarks)

The Bookmarks feature includes Android share sheet integration. No additional configuration needed - it works out of the box!

### Widgets

The app includes widgets for quick actions:
- Quick Save Bookmark widget
- Quick Note widget (coming soon)

## 🏛️ Modular Architecture Details

### Feature Isolation
Each feature module works independently with clean API boundaries.

### Navigation System
Centralized route definitions in `Routes.kt` avoiding circular dependencies.

### Dependency Injection
Koin modules organized by layer:
- `NetworkModule`: HTTP client and API services
- `DataModule`: Repository implementations
- `DomainModule`: Use cases
- Feature-specific modules

### Data Flow
Unidirectional data flow pattern:
1. UI Events → ViewModels
2. State Updates → StateFlow
3. UI Rendering ← State

## 📖 Documentation

- [Deck API Integration](docs/DECK_API_INTEGRATION.md)
- [Bookmarks API Integration](docs/BOOKMARKS_APP_ANALYSIS.md)
- [Notes API Integration](docs/NOTES_APP_ANALYSIS.md)

## 🤝 Contributing

Contributions are welcome! Please feel free to submit a Pull Request.

1. Fork the project
2. Create your feature branch (`git checkout -b feature/AmazingFeature`)
3. Commit your changes (`git commit -m 'Add some AmazingFeature'`)
4. Push to the branch (`git push origin feature/AmazingFeature`)
5. Open a Pull Request

## 📄 License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

## 🙏 Acknowledgments

- Architecture inspired by [AdventureLog-Client](https://github.com/DesarrolloAntonio/AdventureLog-Client)
- Nextcloud team for the excellent server platform
- Kotlin Multiplatform team at JetBrains

## 👨‍💻 Author

**Your Name**
- GitHub: [@yourusername](https://github.com/yourusername)

---

Built with ❤️ using Kotlin Multiplatform & Compose
