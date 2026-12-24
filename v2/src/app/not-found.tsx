import Link from "next/link";

export default function NotFound() {
  return <main className="gate" id="main"><h1>We can&apos;t find that page</h1><p>The link may be old, or it may belong to another account.</p><Link className="button" href="/app">Go to my wallet</Link></main>;
}
