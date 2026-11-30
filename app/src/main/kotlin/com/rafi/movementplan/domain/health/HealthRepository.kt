package com.rafi.movementplan.domain.health

/**
 * Port for Health Connect, unused until v2.6.
 * Weight and walk rows already carry a source of MANUAL or, later, HEALTH_CONNECT.
 * Manual entries win if both exist.
 */
interface HealthRepository
