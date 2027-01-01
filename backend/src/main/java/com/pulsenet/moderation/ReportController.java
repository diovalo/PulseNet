package com.pulsenet.moderation;

import com.pulsenet.moderation.ModerationDtos.ReportRequest;
import com.pulsenet.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Reports")
public class ReportController {

  private final ReportService reports;
  private final CurrentUser currentUser;

  public ReportController(ReportService reports, CurrentUser currentUser) {
    this.reports = reports;
    this.currentUser = currentUser;
  }

  @Operation(summary = "Report a post to the moderators")
  @PostMapping("/posts/{id:\\d+}/reports")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public void reportPost(@PathVariable long id, @Valid @RequestBody ReportRequest body) {
    reports.reportPost(currentUser.id(), id, body);
  }

  @Operation(summary = "Report an account to the moderators")
  @PostMapping("/users/{id:\\d+}/reports")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public void reportUser(@PathVariable long id, @Valid @RequestBody ReportRequest body) {
    reports.reportUser(currentUser.id(), id, body);
  }
}
