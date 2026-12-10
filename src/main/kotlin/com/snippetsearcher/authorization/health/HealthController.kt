package com.snippetsearcher.authorization.health

import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@RestController
class HealthController {

    @GetMapping("/")
    fun getHealth(): ResponseEntity<String> =
        ResponseEntity.ok().body("I'm alive!")
}