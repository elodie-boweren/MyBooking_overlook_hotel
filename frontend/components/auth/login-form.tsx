"use client"

import { useSearchParams } from "next/navigation"
import { useAuth } from "@/components/auth-provider"
import { Button } from "@/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card"
import { Alert, AlertDescription } from "@/components/ui/alert"
import { Loader2, ShieldCheck } from "lucide-react"

interface LoginFormProps {
  redirectTo?: string
}

export function LoginForm({ redirectTo = "/rooms" }: LoginFormProps) {
  const { login, register, isLoading } = useAuth()
  const searchParams = useSearchParams()
  const authError = searchParams?.get("error")

  return (
    <Card className="w-full max-w-md mx-auto">
      <CardHeader className="text-center">
        <div className="flex justify-center mb-2">
          <ShieldCheck className="h-10 w-10 text-primary" />
        </div>
        <CardTitle className="text-2xl font-bold">Welcome Back</CardTitle>
        <CardDescription>
          Sign in securely with MyBooking Identity (Keycloak SSO)
        </CardDescription>
      </CardHeader>
      <CardContent className="space-y-4">
        {authError && (
          <Alert variant="destructive">
            <AlertDescription>
              Authentication could not be completed. Please try signing in again.
            </AlertDescription>
          </Alert>
        )}

        <Button
          type="button"
          className="w-full"
          disabled={isLoading}
          onClick={() => login(redirectTo)}
        >
          {isLoading ? (
            <>
              <Loader2 className="mr-2 h-4 w-4 animate-spin" />
              Checking session...
            </>
          ) : (
            "Continue to Sign In"
          )}
        </Button>

        <div className="mt-6 text-center text-sm">
          <span className="text-muted-foreground">Don&apos;t have an account? </span>
          <Button
            type="button"
            variant="link"
            className="p-0 h-auto font-normal"
            onClick={() => register(redirectTo)}
          >
            Create an account
          </Button>
        </div>
      </CardContent>
    </Card>
  )
}
