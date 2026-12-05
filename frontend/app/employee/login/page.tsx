"use client"

import Link from "next/link"
import { Building2, ShieldCheck, Users } from "lucide-react"
import { useAuth } from "@/components/auth-provider"
import { Button } from "@/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card"

export default function EmployeeLogin() {
  const { login, isLoading } = useAuth()

  return (
    <div className="min-h-screen bg-gradient-to-br from-slate-50 to-slate-100 flex items-center justify-center p-4">
      <div className="w-full max-w-md">
        <div className="text-center mb-8">
          <div className="flex items-center justify-center gap-2 mb-4">
            <Building2 className="h-8 w-8 text-blue-600" />
            <span className="text-2xl font-bold text-gray-900">MyBooking</span>
          </div>
          <div className="flex items-center justify-center gap-2 mb-2">
            <Users className="h-5 w-5 text-gray-600" />
            <span className="text-lg font-semibold text-gray-700">Employee Portal</span>
          </div>
          <p className="text-gray-600">Access your schedule, tasks, and announcements</p>
        </div>

        <Card>
          <CardHeader className="text-center">
            <div className="flex justify-center mb-2">
              <ShieldCheck className="h-8 w-8 text-blue-600" />
            </div>
            <CardTitle>Employee Sign In</CardTitle>
            <CardDescription>
              Sign in with your organization account via Keycloak SSO
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            <Button
              type="button"
              className="w-full"
              disabled={isLoading}
              onClick={() => login("/employee/dashboard")}
            >
              {isLoading ? "Checking session..." : "Sign In with Staff SSO"}
            </Button>

            <div className="mt-4 pt-4 border-t text-center">
              <Link href="/" className="text-sm text-blue-600 hover:text-blue-800">
                ← Back to Customer Portal
              </Link>
            </div>
          </CardContent>
        </Card>
      </div>
    </div>
  )
}
