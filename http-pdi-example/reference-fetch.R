#!/usr/bin/env Rscript

# R-side reference for the HTTP retrieval portion only. Uses the system curl
# executable so no native R libcurl headers are required on the workstation.
suppressPackageStartupMessages(library(jsonlite))

main <- function() {
args <- commandArgs(trailingOnly = TRUE)
if (length(args) < 2L) {
  stop("Usage: reference-fetch.R <loopback-endpoint> <IV_GSTRP> [valid|missing|wrong]")
}
endpoint <- sub("/$", "", args[[1]])
start <- args[[2]] # Deliberately pass through unchanged; no date conversion.
auth_mode <- if (length(args) >= 3L) args[[3]] else "valid"
if (!auth_mode %in% c("valid", "missing", "wrong")) stop("Unknown auth mode")

username <- Sys.getenv("PPORDERHEAD_TEST_USER", unset = "")
password <- Sys.getenv("PPORDERHEAD_TEST_PASSWORD", unset = "")
if (auth_mode == "missing") {
  username <- ""
  password <- ""
} else if (auth_mode == "wrong") {
  password <- paste0(password, ".wrong")
}

query <- paste0("method=READ_PPORDERHEAD&SAP-CLIENT=501&IV_GSTRP=", URLencode(start, reserved = TRUE))
url <- paste0(endpoint, "/ddk/solunio?", query)
cat("Request: POST", url, "Accept: application/json; body: empty\n")

temporary <- tempfile("pporderhead-")
on.exit(unlink(temporary, recursive = TRUE), add = TRUE)
dir.create(temporary, mode = "0700")
body_file <- file.path(temporary, "response.json")
header_file <- file.path(temporary, "headers.txt")
config_file <- file.path(temporary, "curl.conf")

quote_curl <- function(value) {
  escaped <- gsub("\\\\", "\\\\\\\\", value)
  escaped <- gsub('"', '\\"', escaped, fixed = TRUE)
  paste0('"', escaped, '"')
}
config <- c(
  paste0("request = ", quote_curl("POST")),
  paste0("header = ", quote_curl("Accept: application/json")),
  paste0("output = ", quote_curl(body_file)),
  paste0("dump-header = ", quote_curl(header_file)),
  'write-out = "%{http_code}"'
)
if (nzchar(username) && nzchar(password)) {
  config <- c(config, paste0("user = ", quote_curl(paste0(username, ":", password))))
}
writeLines(config, config_file, useBytes = TRUE)
Sys.chmod(config_file, mode = "0600")

status_output <- suppressWarnings(system2("curl", c("--silent", "--show-error", "--config", shQuote(config_file), shQuote(url)), stdout = TRUE, stderr = TRUE))
curl_status <- attr(status_output, "status")
if (!is.null(curl_status) && curl_status != 0L) stop("curl transport failed; inspect local simulator availability")
http_status <- suppressWarnings(as.integer(tail(status_output, 1L)))
if (is.na(http_status)) stop("Could not read HTTP status from curl")
cat("HTTP status:", http_status, "\n")

if (http_status != 200L) {
  # Do not parse a failed response as an empty result set.
  response_headers <- tolower(readLines(header_file, warn = FALSE, encoding = "UTF-8"))
  if (http_status == 401L && !any(grepl("^www-authenticate: *basic", response_headers))) {
    stop("The 401 response is missing WWW-Authenticate: Basic")
  }
  cat("Authentication/request failed; response is not a result set.\n")
  if (auth_mode %in% c("missing", "wrong") && http_status == 401L) return(invisible(NULL))
  stop("Unexpected HTTP status")
}
if (auth_mode != "valid") stop("Expected a 401 for a non-valid authentication mode")

response_text <- paste(readLines(body_file, warn = FALSE, encoding = "UTF-8"), collapse = "\n")
response <- jsonlite::fromJSON(response_text, simplifyVector = FALSE)
if (!is.list(response) || !"head" %in% names(response) || !is.list(response$head)) {
  stop("Response is not a JSON object with an array-valued head")
}
orders <- response$head
cat("Parsed order headers:", length(orders), "\n")
for (order in orders) cat("aufnr:", order$aufnr, "gstrp:", order$gstrp, "pgmng:", if (is.null(order$pgmng)) "<null>" else order$pgmng, "\n")
if (length(orders) == 2L && identical(orders[[1]]$aufnr, "000002172889") && is.null(orders[[1]]$optional_note)) {
  cat("PASS: leading zeros retained; optional null retained.\n")
}
}

main()
