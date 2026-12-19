import type { Metadata } from 'next';
import Link from 'next/link';
import './globals.css';

export const metadata: Metadata = {
  title: 'Larkfield — coach morning list',
  description: 'Who to call today, why, and what happens for everyone else.',
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en">
      <body>
        <header className="masthead">
          <div className="masthead-inner">
            <Link href="/" className="wordmark">
              Larkfield<span> Health</span>
            </Link>
            <nav>
              <Link href="/">Morning lists</Link>
              <Link href="/outreach">Automated outreach</Link>
              <Link href="/clients">Client engagement</Link>
            </nav>
          </div>
        </header>
        <main className="shell">{children}</main>
      </body>
    </html>
  );
}
