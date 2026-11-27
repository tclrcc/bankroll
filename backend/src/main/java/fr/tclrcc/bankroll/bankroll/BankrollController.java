package fr.tclrcc.bankroll.bankroll;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/bankroll")
class BankrollController {

    private final BankrollService service;

    BankrollController(BankrollService service) {
        this.service = service;
    }

    @GetMapping("/resume")
    ResumeReponse resume() {
        return service.resume();
    }
}
