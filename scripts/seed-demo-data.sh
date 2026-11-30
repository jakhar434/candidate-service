#!/usr/bin/env bash
# Creates 8 sample candidates through the API, so search and filters can be tried out.
# Start the application first, then run:  ./scripts/seed-demo-data.sh
# Running it twice is safe: existing emails are rejected with 409 and nothing is duplicated.
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"

create() {
  local status
  status=$(curl -s -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' -d "$1" "$BASE_URL/api/v1/candidates")
  echo "POST /api/v1/candidates -> $status"
}

create '{"firstName":"Asha","lastName":"Rao","email":"asha.rao@example.com","phone":"+91 98450 11111","location":"Bengaluru","yearsOfExperience":5,"skills":["java","spring","postgresql"],"status":"INTERVIEWING"}'
create '{"firstName":"Ravi","lastName":"Kumar","email":"ravi.kumar@example.com","location":"Pune","yearsOfExperience":2,"skills":["javascript","react","typescript"],"status":"NEW"}'
create '{"firstName":"Meera","lastName":"Iyer","email":"meera.iyer@example.com","location":"Bengaluru","yearsOfExperience":8,"skills":["python","java","machine-learning"],"status":"SCREENING"}'
create '{"firstName":"John","lastName":"Mathew","email":"john.mathew@example.com","location":"Hyderabad","yearsOfExperience":1,"skills":["selenium","java"],"status":"REJECTED"}'
create '{"firstName":"Priya","lastName":"Sharma","email":"priya.sharma@example.com","location":"Mumbai","yearsOfExperience":12,"skills":["java","leadership","aws"],"status":"OFFERED"}'
create '{"firstName":"Arjun","lastName":"Nair","email":"arjun.nair@example.com","location":"Chennai","yearsOfExperience":6,"skills":["kubernetes","aws","terraform"],"status":"HIRED"}'
create '{"firstName":"Fatima","lastName":"Khan","email":"fatima.khan@example.com","location":"Bengaluru","yearsOfExperience":4,"skills":["javascript","java","react"],"status":"SCREENING"}'
create '{"firstName":"Vikram","lastName":"Singh","email":"vikram.singh@example.com","location":"Delhi","yearsOfExperience":9,"skills":["go","kubernetes","postgresql"],"status":"NEW"}'
