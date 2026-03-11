package com.marvin.onboarding_backend.controller;

import com.marvin.onboarding_backend.model.User;
import com.marvin.onboarding_backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/auth")
public class AuthController {

    @Autowired
    private UserRepository userRepository;

    @PostMapping("/signup")
    public String signup(@RequestBody Map<String,String> payload) {

        String username = payload.get("username");
        String password = payload.get("password");

        if(userRepository.findByUsername(username).isPresent()){
            return "User already exists";
        }

        User user = new User(username,password,"USER");
        userRepository.save(user);

        return "User created successfully";
    }
}