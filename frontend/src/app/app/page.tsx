"use client";

import { useEffect } from "react";
import { useRouter } from "next/navigation";
import { getAuthToken, getAuthUser } from "@/lib/api";

export default function AppRoot() {
  const router = useRouter();

  useEffect(() => {
    const token = getAuthToken();
    const user = getAuthUser();
    if (!token) {
      router.replace("/login");
      return;
    }
    const org = user?.orgSlug || "demo";
    const project = user?.projectSlug || "web-app";
    router.replace(`/app/${org}/${project}/dashboard`);
  }, [router]);

  return null;
}
