"use client"

// React hooks for BFF-backed API integration with SWR

import useSWR from "swr"
import { useState } from "react"
import { useAuth } from "@/components/auth-provider"
import {
  apiClient,
  API_ENDPOINTS,
  ApiError,
  type User,
  type Room,
  type Reservation,
  type DashboardData,
  type CreateReservationRequest,
  type CreateRoomRequest,
} from "./api"

export { useAuth }

const fetcher = <T = unknown>(url: string): Promise<T> => apiClient.get<T>(url)

export function useRooms() {
  const { data, error, mutate } = useSWR<Room[]>(API_ENDPOINTS.ROOMS.LIST, fetcher)
  return {
    rooms: data,
    isLoading: !error && !data,
    error,
    mutate,
  }
}

export function useRoom(roomPublicId: string) {
  const { data, error, mutate } = useSWR<Room>(
    roomPublicId ? API_ENDPOINTS.ROOMS.GET(roomPublicId) : null,
    fetcher,
  )
  return {
    room: data,
    isLoading: !error && !data,
    error,
    mutate,
  }
}

export function useCreateRoom() {
  const [isLoading, setIsLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const createRoom = async (roomData: CreateRoomRequest): Promise<Room | null> => {
    setIsLoading(true)
    setError(null)
    try {
      return await apiClient.post<Room>(API_ENDPOINTS.ADMIN_ROOMS.CREATE, roomData)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Failed to create room")
      return null
    } finally {
      setIsLoading(false)
    }
  }

  return { createRoom, isLoading, error }
}

export function useMyReservations() {
  const { data, error, mutate } = useSWR<Reservation[]>(
    API_ENDPOINTS.CLIENT_RESERVATIONS.MY,
    fetcher,
  )
  return {
    bookings: data,
    isLoading: !error && !data,
    error,
    mutate,
  }
}

export function useCreateBooking() {
  const [isLoading, setIsLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const createBooking = async (
    bookingData: CreateReservationRequest,
  ): Promise<Reservation | null> => {
    setIsLoading(true)
    setError(null)
    try {
      return await apiClient.post<Reservation>(API_ENDPOINTS.CLIENT_RESERVATIONS.CREATE, bookingData)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Failed to create booking")
      return null
    } finally {
      setIsLoading(false)
    }
  }

  return { createBooking, isLoading, error }
}

export function useDashboardStats() {
  const { data, error, mutate } = useSWR<DashboardData>(API_ENDPOINTS.ANALYTICS.DASHBOARD, fetcher)
  return {
    stats: data,
    isLoading: !error && !data,
    error,
    mutate,
  }
}

export function useUsers() {
  const { data, error, mutate } = useSWR<User[]>(API_ENDPOINTS.ADMIN_USERS.ALL, fetcher)
  return {
    users: data,
    isLoading: !error && !data,
    error,
    mutate,
  }
}

export function useUpdateResource<T>(endpoint: string) {
  const [isLoading, setIsLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const updateResource = async (data: Partial<T>): Promise<T | null> => {
    setIsLoading(true)
    setError(null)
    try {
      return await apiClient.put<T>(endpoint, data)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Update failed")
      return null
    } finally {
      setIsLoading(false)
    }
  }

  return { updateResource, isLoading, error }
}

export function useDeleteResource() {
  const [isLoading, setIsLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const deleteResource = async (endpoint: string): Promise<boolean> => {
    setIsLoading(true)
    setError(null)
    try {
      await apiClient.delete(endpoint)
      return true
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Delete failed")
      return false
    } finally {
      setIsLoading(false)
    }
  }

  return { deleteResource, isLoading, error }
}
