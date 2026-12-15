# FlagFlow - Next.js SaaS Frontend

FlagFlow is a premium SaaS frontend for managing Feature Flags and Remote Configurations. It provides a sleek, dark-mode first interface with high-performance interactions, built on the cutting-edge Next.js 15 App Router.

## 🚀 Features

- **Beautiful Dark Mode UI**: Designed with Tailwind CSS v4 and Radix UI primitives.
- **Dynamic Dashboards**: Visualize flag evaluations and SDK connection health.
- **Feature Flag Management**: Create, toggle, and configure feature flags with advanced targeting rules across multiple environments (Dev, Staging, Prod).
- **Remote Config Editor**: Manage dynamic variables supporting JSON, Strings, Numbers, and Booleans.
- **Micro-Animations**: Butter-smooth transitions powered by Framer Motion.
- **API Key & Audit Management**: Built-in views for security management and compliance.

## 🛠️ Technology Stack

- **Framework**: Next.js 15 (React 19)
- **Styling**: Tailwind CSS v4, Lucide React (Icons)
- **State Management**: Zustand
- **Animations**: Framer Motion
- **Components**: Radix UI
- **Data Fetching**: Mock Data Services (Ready for REST API Integration)

## 📂 Architecture

- `/src/app/app` - Authenticated dashboard layout and pages.
- `/src/app/(auth)` - Public authentication pages (Login/Signup).
- `/src/components` - Reusable UI components (Shared, Layout, Flags).
- `/src/store` - Global Zustand state.
- `/src/lib` - Utility functions and mock data layer.
- `/src/types` - TypeScript interfaces matching the backend schema.

## 🏃‍♂️ Getting Started

### Prerequisites
- Node.js 18+
- npm or yarn

### Installation & Run

1. Navigate to the project directory:
   ```bash
   cd flagflow
   ```
2. Install dependencies:
   ```bash
   npm install
   ```
3. Start the development server:
   ```bash
   npm run dev
   ```

Open [http://localhost:3000](http://localhost:3000) with your browser to see the result. The application is currently configured to use mock data for immediate UI exploration.

## 🔗 Backend Integration
The UI is strictly typed via `src/types/index.ts` to exactly match the JSON responses provided by the FlagFlow Spring Boot backend. To connect to a live backend, simply replace the `src/lib/mock-data.ts` references with actual `fetch` or React Query calls to your API endpoints.
