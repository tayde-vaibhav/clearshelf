#!/usr/bin/env bash
# Read-only owner evidence collection. Do not run with shell tracing.
set +x
set -u -o pipefail
export LC_ALL=C
export PAGER=cat

usage() {
  printf '%s\n' 'Usage: bash oci-cost-capacity.sh YYYY-MM-DD YYYY-MM-DD [--check-only]' \
    'Use UTC dates in one billing month, starting on day 01; end is exclusive.' \
    'Set PHASE7_TENANCY_OCID, PHASE7_HOME_REGION and PHASE7_VM_REGION privately.' \
    'Optional: PHASE7_VM_OCID, PHASE7_VM_COMPARTMENT_OCID and PHASE7_VM_AD.' \
    'Optional: PHASE7_EVIDENCE_COMPARTMENT_OCID and PHASE7_DB_REGION for inventory scope.'
}

supplemental=no
if [[ ${1:-} == --supplemental ]]; then supplemental=yes; shift; fi
if [[ ${1:-} == --help ]]; then usage; exit 0; fi
if [[ $# -lt 2 || $# -gt 3 || ( $# == 3 && $3 != --check-only ) ]]; then
  usage >&2
  exit 2
fi

for tool in oci jq timeout date awk; do
  command -v "$tool" >/dev/null || { printf 'Missing tool: %s\n' "$tool"; exit 2; }
done

start=$1
end=$2
today=$(date -u +%F)
if [[ ! $start =~ ^[0-9]{4}-[0-9]{2}-01$ || ! $end =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ||
      $(date -u -d "$start" +%F 2>/dev/null) != "$start" ||
      $(date -u -d "$end" +%F 2>/dev/null) != "$end" ||
      ! $end > $start || $end > $today ||
      $end > $(date -u -d "$start +1 month" +%F 2>/dev/null) ]]; then
  printf '%s\n' 'Invalid UTC billing window.'
  exit 2
fi
tenancy=${PHASE7_TENANCY_OCID:-}
home_region=${PHASE7_HOME_REGION:-}
vm_region=${PHASE7_VM_REGION:-}
vm=${PHASE7_VM_OCID:-}
vm_compartment=${PHASE7_VM_COMPARTMENT_OCID:-}
vm_ad=${PHASE7_VM_AD:-}
evidence_compartment=${PHASE7_EVIDENCE_COMPARTMENT_OCID:-${vm_compartment:-$tenancy}}
db_region=${PHASE7_DB_REGION:-$vm_region}
region_pattern='^[a-z][a-z0-9-]+-[0-9]+$'
if [[ ! $tenancy =~ ^ocid1[.]tenancy[.][a-z0-9]+[.][.][a-z0-9]+$ ||
      ! $home_region =~ $region_pattern || ! $vm_region =~ $region_pattern ]]; then
  printf '%s\n' 'Missing or invalid tenancy OCID, home region, or VM region.'
  exit 2
fi
if [[ ( -n $vm && ! $vm =~ ^ocid1[.]instance[.][a-z0-9]+[.][a-z0-9-]+[.][a-z0-9]+$ ) ||
      ( -n $vm_compartment && ! $vm_compartment =~ ^ocid1[.](compartment|tenancy)[.][a-z0-9]+[.][.][a-z0-9]+$ ) ||
      ! $evidence_compartment =~ ^ocid1[.](compartment|tenancy)[.][a-z0-9]+[.][.][a-z0-9]+$ ||
      ! $db_region =~ $region_pattern ||
      ( -n $vm_ad && ! $vm_ad =~ ^[a-zA-Z0-9]+:[a-zA-Z0-9-]+-AD-[0-9]+$ ) ]]; then
  printf '%s\n' 'Invalid optional VM OCID, compartment OCID, or full availability domain.'
  exit 2
fi

version=$(timeout -k 2s 10s oci --version 2>/dev/null)
if [[ ! $version =~ ^[0-9]+[.][0-9]+[.][0-9]+$ ]]; then version=unknown; fi
printf 'OCI CLI version: %s\n' "$version"

usage_command=(usage-api usage-summary request-summarized-usages)
limits_command=(limits value list)
availability_command=(limits resource-availability get)
metrics_command=(monitoring metric-data summarize-metrics-data)
supports() {
  local help flag
  help=$(timeout -k 2s 15s oci "$@" --help 2>/dev/null) || return 1
  for flag in $required_flags; do
    [[ $help =~ (^|[[:space:],])--$flag([[:space:],=]|$) ]] || return 1
  done
}
required_flags='region output no-retry connection-timeout read-timeout'
supports || { printf '%s\n' 'Global CLI preflight failed; no API calls made.'; exit 2; }
required_flags='tenant-id time-usage-started time-usage-ended granularity query-type page'
usage_ready=no
if supports "${usage_command[@]}"; then usage_ready=yes; fi
required_flags+=' group-by'
grouped_ready=no
if supports "${usage_command[@]}"; then grouped_ready=yes; fi
required_flags='compartment-id service-name all'
limits_ready=no
if supports "${limits_command[@]}"; then limits_ready=yes; fi
required_flags='compartment-id service-name limit-name availability-domain'
availability_ready=no
if supports "${availability_command[@]}"; then availability_ready=yes; fi
required_flags='compartment-id namespace query-text start-time end-time resolution'
metrics_ready=no
if supports "${metrics_command[@]}"; then metrics_ready=yes; fi
printf 'Preflight: usage=%s grouped=%s limits=%s availability=%s monitoring=%s\n' \
  "$usage_ready" "$grouped_ready" "$limits_ready" "$availability_ready" "$metrics_ready"
if [[ ${3:-} == --check-only ]]; then
  [[ $usage_ready == yes && $grouped_ready == yes &&
     $availability_ready == yes && $metrics_ready == yes ]]
  exit
fi

# Keep raw responses in memory; emit only bounded provider fields and aggregates.
api_diagnostics() {
  awk -v operation="$1" '
    /"status"[[:space:]]*:[[:space:]]*[1-5][0-9][0-9]/ {
      match($0, /:[[:space:]]*[1-5][0-9][0-9]/); status=substr($0,RSTART+RLENGTH-3,3)
    }
    /"code"[[:space:]]*:/ {
      for (i in codes) if (index($0, "\"" i "\"")) category=i
    }
    /No such option|Invalid value for|Missing option/ {category="CLI_ARGUMENT_ERROR"}
    /ReadTimeout|ConnectTimeout|timed out/ {category="TIMEOUT"}
    BEGIN {
      split("InvalidParameter InvalidRequest NotAuthenticated NotAuthorized NotAuthorizedOrNotFound LimitExceeded TooManyRequests InternalServerError ServiceUnavailable", names)
      for (i in names) codes[names[i]]=1
    }
    NF {seen=1}
    END {if (seen) printf "%s diagnostic: category=%s http=%s\n", operation,
      category ? category : "UNCLASSIFIED", status ? status : "unknown" > "/dev/stderr"}
  '
}

api() {
  local operation=$1 region=$2
  shift 2
  timeout -k 2s 20s oci --region "$region" --output json --no-retry \
    --connection-timeout 5 --read-timeout 12 "$@" 2> >(api_diagnostics "$operation")
}

collect_usage() {
  local kind=$1 mode=$2 attempt response token='' previous status rows='[]'
  local -a page_args=() seen=() grouping=()
  [[ $usage_ready == yes ]] || { printf '%s UNKNOWN (preflight)\n' "$kind"; return 1; }
  if [[ $mode == grouped ]]; then
    [[ $grouped_ready == yes ]] || { printf '%s UNKNOWN (grouped preflight)\n' "$kind"; return 1; }
    local dimension=currency
    if [[ $kind == USAGE ]]; then dimension=unit; fi
    grouping=(--group-by "[\"service\",\"skuPartNumber\",\"skuName\",\"$dimension\"]")
  fi

  for ((attempt=1; attempt<=4; attempt++)); do
    response=$(api "$kind/$mode/page-$attempt" "$home_region" "${usage_command[@]}" --tenant-id "$tenancy" \
      --time-usage-started "${start}T00:00:00Z" --time-usage-ended "${end}T00:00:00Z" \
      --granularity DAILY --query-type "$kind" "${grouping[@]}" "${page_args[@]}")
    status=$?
    if (( status != 0 )); then
      printf '%s UNKNOWN (page %s failed, exit %s; subtotal withheld)\n' "$kind" "$attempt" "$status"
      return 1
    fi
    if ! jq -e '(.data.items | type == "array") and
      ((.["opc-next-page"] // "") | type == "string")' >/dev/null 2>&1 <<<"$response"; then
      printf '%s UNKNOWN (empty or invalid response)\n' "$kind"
      return 1
    fi
    rows=$(jq -c --argjson prior "$rows" '$prior + .data.items' <<<"$response") || return 1
    token=$(jq -r '.["opc-next-page"] // ""' <<<"$response") || return 1
    if [[ -z $token ]]; then
      if [[ $mode == aggregate ]]; then
        jq -e '
          map(.["computed-amount"]) as $amounts |
          ([.[].currency | strings | select(test("^[A-Z]{3}$"))] | unique) as $currencies |
          {query:"COST", scope:"UNGROUPED_FALLBACK", rows:($amounts | length),
           currency:(if ($currencies | length) == 1 then $currencies[0] else null end),
           reported_sum:(if ($amounts | length) == 0 or any($amounts[]; type != "number")
             or ($currencies | length) > 1
             or (($currencies | length) == 0 and any(.[]; (.currency // "" | tostring | test("^\\s*$") | not)))
             or (($currencies | length) == 1 and any(.[]; .currency != $currencies[0]))
             then null else ($amounts | add) end),
           category_attribution:"UNKNOWN"}
        ' <<<"$rows"
        return
      fi
      jq --arg kind "$kind" '
        def safe: if type == "string" and test("^[A-Za-z0-9 ._()/,+:-]{1,120}$")
                     and (test("ocid1"; "i") | not) then . else null end;
        def a1_meter:
          (.unit | strings // "") as $unit |
          if .["sku-part-number"] == "B93297" and
             ($kind == "COST" or ($unit | test("^OCPU Per Hour$"; "i"))) then "ocpu_hours"
          elif .["sku-part-number"] == "B93298" and
             ($kind == "COST" or ($unit | test("^Gigabyte Per Hour$"; "i"))) then "memory_gb_hours"
          else null end;
        def category:
          if test("ampere.*a1|a1[ ._-]*flex"; "i") then "A1"
          elif test("public.*ip|ipv4"; "i") then "public-ip"
          elif test("outbound.*(transfer|data)|egress"; "i") then "egress"
          elif test("(volume|block|boot).*backup|backup.*volume"; "i") then "volume-backup"
          elif test("block.*(storage|volume)|boot.*volume"; "i") then "block-storage"
          else "other" end;
        def value: if $kind == "COST" then .["computed-amount"] else .["computed-quantity"] end;
        map(select(type == "object") | a1_meter as $meter | {
          category: (if $meter != null then "A1"
            elif .["sku-part-number"] == "B93297" or .["sku-part-number"] == "B93298" then "other"
            else ((.["sku-name"] | strings // "") | category) end),
          meter: $meter,
          sku: (.["sku-part-number"] | safe), name: (.["sku-name"] | safe),
          service: (.service | safe), region: (.region | safe), unit: (.unit | safe),
          period_start: (.["time-usage-started"] | safe),
          currency: (if $kind == "COST" then (.currency | strings | select(test("^[A-Z]{3}$")) // null) else null end),
          value: (value | if type == "number" then . else null end)
        }) as $rows |
        {query:$kind, status:(if length == 0 then "UNKNOWN_NO_ROWS"
          elif ($rows | length) != length or any($rows[]; .value == null or .sku == null or
            (if $kind == "COST" then .currency == null
             else .unit == null end)) then "INCOMPLETE"
          else "RETURNED_ROWS" end),
         rows:($rows | map(select(.category != "other"))),
         a1_usage: (if $kind == "USAGE" then
           [$rows[] | select(.meter != null)] | group_by([.meter,.unit]) |
           map({meter:.[0].meter, unit:.[0].unit, rows:length,
                reported_total:(if any(.[]; .value == null) then null else (map(.value) | add) end)})
           else [] end),
         unmatched_skus:($rows | map(select(.category == "other")) |
           group_by([.sku,.name,.service,.region,.unit,.currency]) |
           map(.[0] as $first | map(.value) as $values |
             ($first | del(.category,.meter,.period_start,.value)) +
             {rows:length, total:(if any($values[]; . == null) or $first.sku == null or
                 (if $kind == "COST" then
                    $first.currency == null or ($first.currency | test("[A-Za-z]") | not)
                  else $first.unit == null end)
                 then null else ($values | add) end)}))}
      ' <<<"$rows" || return 1
      jq -e 'length > 0' >/dev/null <<<"$rows"
      return
    fi
    for previous in "${seen[@]}"; do
      if [[ $token == "$previous" ]]; then printf '%s UNKNOWN (repeated page token)\n' "$kind"; return 1; fi
    done
    seen+=("$token")
    page_args=(--page "$token")
  done
  printf '%s UNKNOWN (page cap reached; subtotal withheld)\n' "$kind"
  return 1
}

availability_calls=0
collect_availability() {
  local region=$1 service=$2 limit=$3 scope=$4 ad=$5 response status
  local -a ad_args=()
  if [[ $availability_ready != yes ]]; then
    printf 'Availability %s/%s UNKNOWN (preflight)\n' "$region" "$limit"
    return 1
  fi
  case $scope in
    AD)
      if [[ ! $ad =~ ^[a-zA-Z0-9]+:[a-zA-Z0-9-]+-AD-[0-9]+$ ]]; then
        printf 'Availability %s/%s UNKNOWN (AD not supplied)\n' "$region" "$limit"
        return 1
      fi
      ad_args=(--availability-domain "$ad")
      ;;
    REGION|GLOBAL) ;;
    *) printf 'Availability %s/%s UNKNOWN (scope)\n' "$region" "$limit"; return 1 ;;
  esac
  if (( availability_calls >= 10 )); then
    printf 'Availability %s/%s UNKNOWN (query cap)\n' "$region" "$limit"
    return 1
  fi
  ((availability_calls+=1))
  response=$(api "availability/$limit" "$region" "${availability_command[@]}" \
    --compartment-id "${vm_compartment:-$tenancy}" --service-name "$service" \
    --limit-name "$limit" "${ad_args[@]}")
  status=$?
  if (( status != 0 )); then
    printf 'Availability %s/%s UNKNOWN (unsupported, denied or failed; exit %s)\n' "$region" "$limit" "$status"
    return 1
  fi
  if ! jq -e 'type == "object"' >/dev/null 2>&1 <<<"$response"; then
    printf 'Availability %s/%s UNKNOWN (empty or invalid response)\n' "$region" "$limit"
    return 1
  fi
  jq --arg region "$region" --arg limit "$limit" --arg scope "$scope" \
    --arg ad "${ad##*-AD-}" --arg compartment "$([[ -z $vm_compartment || $vm_compartment == "$tenancy" ]] && printf root || printf target)" '
    (.data | objects // {}) as $data |
    {region:$region, limit:$limit, scope:$scope, compartment:$compartment,
     ad_number:(if $scope == "AD" then ($ad | tonumber) else null end),
     status:(if $data == {} then "UNKNOWN_NO_DATA"
             elif any([$data.used,$data.available][]; type != "number") then "INCOMPLETE"
             else "RETURNED_AVAILABILITY" end),
     used:($data.used | numbers // null), available:($data.available | numbers // null)}
  ' <<<"$response"
}

collect_limits() {
  local region=$1 service=$2 response status
  local limit scope ad names
  case $service in
    compute) names='^standard-a1-(core|memory)(-regional)?-count$' ;;
    block-storage) names='^(volume-count|total-storage-gb|volume-backup-count|boot-volume-count|boot-volume-backup-count)$' ;;
    vcn) names='^(reserved-public-ip-count|ephemeral-public-ip-count)$' ;;
    *) return 1 ;;
  esac
  [[ $limits_ready == yes ]] || { printf 'Limits %s/%s UNKNOWN (preflight)\n' "$region" "$service"; return 1; }
  response=$(api "limits/$service" "$region" "${limits_command[@]}" --compartment-id "$tenancy" --service-name "$service" --all)
  status=$?
  if (( status != 0 )); then
    printf 'Limits %s/%s UNKNOWN (exit %s)\n' "$region" "$service" "$status"
    return 1
  fi
  if ! jq -e '(.data | type == "array") and
       ((.["opc-next-page"] // "") == "")' >/dev/null 2>&1 <<<"$response"; then
    printf 'Limits %s/%s UNKNOWN (empty or incomplete response)\n' "$region" "$service"
    return 1
  fi
  jq --arg region "$region" --arg service "$service" --arg names "$names" '
    [.data[] | select((.name | strings // "") | test($names))
      | select(.name | test("^[a-z0-9-]{1,100}$"))
      | {name, limit:(.value | numbers // null),
         scope:(.["scope-type"] | if . == "AD" or . == "REGION" or . == "GLOBAL" then . else null end)}] as $rows |
    {region:$region, service:$service,
     status:(if ($rows | length) == 0 then "UNKNOWN_NO_MATCHING_ROWS"
             elif any($rows[]; .limit == null or .scope == null) then "INCOMPLETE"
             else "RETURNED_LIMIT_VALUES" end), rows:$rows}
  ' <<<"$response"
  while IFS='|' read -r limit scope ad; do
    if [[ $scope == AD && $region == "$vm_region" && -n $vm_ad ]]; then
      [[ -z $ad || $ad == "$vm_ad" ]] || continue
      ad=$vm_ad
    fi
    collect_availability "$region" "$service" "$limit" "$scope" "$ad" || :
  done < <(jq -r --arg names "$names" '
    [.data[] | select((.name | strings // "") | test("^[a-z0-9-]{1,100}$"))
      | select(.name | test($names)) |
      [.name, (if .["scope-type"] == "AD" or .["scope-type"] == "GLOBAL" or .["scope-type"] == "REGION"
               then .["scope-type"] else "" end),
       (.["availability-domain"] | strings | select(test("^[a-zA-Z0-9]+:[a-zA-Z0-9-]+-AD-[0-9]+$")) // "")]]
    | unique[] | join("|")
  ' <<<"$response")
}

collect_metric() {
  local metric=$1 response status
  response=$(api "metric/$metric" "$vm_region" "${metrics_command[@]}" --compartment-id "$vm_compartment" \
    --namespace oci_computeagent --query-text "${metric}[1h]{resourceId=\"$vm\"}.mean()" \
    --start-time "$metric_start" --end-time "$metric_end" --resolution 1h)
  status=$?
  if (( status != 0 )) || ! jq -e '(.data | type == "array") and
    ((.["opc-next-page"] // "") == "")' >/dev/null 2>&1 <<<"$response"; then
    printf 'Metric %s UNKNOWN (failed, empty or incomplete response; exit %s)\n' "$metric" "$status"
    return 1
  fi
  jq --arg metric "$metric" --arg vm "$vm" --arg start "$metric_start" --arg end_time "$metric_end" '
    def utc_epoch:
      if type == "string" then
        sub("\\+00:00$"; "Z") | sub("\\.[0-9]+Z$"; "Z") | try fromdateiso8601 catch null
      else null end;
    ($start | fromdateiso8601) as $first |
    ($end_time | fromdateiso8601) as $last |
    [.data[] | select(.name == $metric and .dimensions.resourceId == $vm)] as $streams |
    [$streams[] | .["aggregated-datapoints"][]? | {hour:(.timestamp | utc_epoch), value}
      | select(.hour != null and .hour >= $first and .hour < $last and
               .hour % 3600 == 0 and (.value | type == "number" and . >= 0))] as $points |
    ($points | map(.hour) | unique | length) as $coverage |
    ($points | map(.value) | sort) as $values |
    ($metric == "CpuUtilization" or $metric == "MemoryUtilization") as $percent |
    ($streams | length == 1) as $single |
    {metric:$metric, start:$start, end_exclusive:$end_time, expected_hours:168,
     observed_hours:$coverage, unit:(if $percent then "percent" else "bytes reported per sample" end),
     status:(if $coverage == 0 then "UNKNOWN_NO_DATA"
       elif ($single | not) or $coverage != 168 or ($points | length) != $coverage or
            ($percent and any($values[]; . > 100)) then "INCOMPLETE"
       else "COMPLETE_HOURLY_PROXY" end)} as $result |
    $result + {
      max_hourly_mean:(if $result.status == "COMPLETE_HOURLY_PROXY" then $values[-1] else null end),
      p95_hourly_mean:(if $result.status == "COMPLETE_HOURLY_PROXY"
                      then $values[((168 * 0.95 | ceil) - 1)] else null end)}
  ' <<<"$response"
}

collect_inventory() {
  local kind=$1 region=$2 response status
  shift 2
  local -a extra=()
  required_flags='compartment-id all'
  if [[ $kind == boot-volume ]]; then
    if [[ $home_region != "$vm_region" || -z $vm_ad ]]; then
      printf '%s UNKNOWN (home-region AD not established)\n' "$kind"
      return 1
    fi
    required_flags+=' availability-domain'
    extra=(--availability-domain "$vm_ad")
  fi
  if ! supports "$@"; then
    printf '%s UNKNOWN (preflight)\n' "$kind"
    return 1
  fi
  response=$(api "inventory/$kind" "$region" "$@" --compartment-id "$evidence_compartment" --all "${extra[@]}")
  status=$?
  if (( status != 0 )) || ! jq -e '((.data.items? // .data) | type == "array") and
      ((.["opc-next-page"] // "") == "")' >/dev/null 2>&1 <<<"$response"; then
    printf '%s UNKNOWN (failed or incomplete response; exit %s)\n' "$kind" "$status"
    return 1
  fi
  jq --arg kind "$kind" --arg region "$region" '
    (.data.items? // .data) as $rows |
    def lifecycle: .["lifecycle-state"] |
      if type == "string" and test("^[A-Z_]{1,32}$") then . else "UNKNOWN" end;
    def allocated: .["size-in-gbs"] | if type == "number" and . > 0 then . else null end;
    ($kind == "boot-volume" or $kind == "block-volume") as $volume |
    [$rows[] | objects | {lifecycle:lifecycle, allocated_gb:allocated}] as $safe |
    {kind:$kind, region:$region, scope:"selected compartment only; boot volumes also limited to selected AD",
     status:(if ($rows | length) == 0 then "NO_VISIBLE_ROWS"
             elif ($rows | length) != ($safe | length) or any($safe[]; .lifecycle == "UNKNOWN")
               or ($volume and any($safe[]; .lifecycle != "TERMINATED" and .allocated_gb == null))
             then "INCOMPLETE" else "VISIBLE_ROWS" end),
     lifecycle_counts:($safe | group_by(.lifecycle) | map({state:.[0].lifecycle,count:length})),
     visible_allocated_gb:(if $volume and ($safe | length) > 0
       and ($safe | length) == ($rows | length)
       and all($safe[]; .lifecycle != "UNKNOWN" and (.lifecycle == "TERMINATED" or .allocated_gb != null))
       then ($safe | map(select(.lifecycle != "TERMINATED") | .allocated_gb) | add)
       else null end)}
  ' <<<"$response"
}

printf 'Collected UTC: %s; usage window: %s to %s (exclusive); no compartment filter\n' \
  "$(date -u +%FT%TZ)" "$start" "$end"
collect_usage USAGE grouped || :
collect_usage COST grouped || collect_usage COST aggregate || :
if [[ $supplemental == yes ]]; then
  collect_availability "$vm_region" block-storage volume-count AD "$vm_ad" || :
  collect_availability "$vm_region" vcn reserved-public-ip-count REGION '' || :
  collect_inventory autonomous-db "$db_region" db autonomous-database list || :
  collect_inventory oracle-db-system "$db_region" db system list || :
  collect_inventory mysql-db-system "$db_region" mysql db-system list || :
  collect_inventory postgresql-db-system "$db_region" psql db-system-collection list-db-systems || :
  collect_inventory boot-volume "$home_region" bv boot-volume list || :
  collect_inventory block-volume "$home_region" bv volume list || :
  collect_inventory boot-backup "$home_region" bv boot-volume-backup list || :
  collect_inventory block-backup "$home_region" bv backup list || :
else
  collect_limits "$home_region" compute || :
  if [[ $home_region != "$vm_region" ]]; then collect_limits "$vm_region" compute || :; fi
  collect_limits "$home_region" block-storage || :
  collect_limits "$vm_region" vcn || :
fi
if [[ $metrics_ready == yes && -n $vm && -n $vm_compartment ]]; then
  metric_end=$(date -u '+%Y-%m-%dT%H:00:00Z')
  metric_start=$(date -u -d "$metric_end -7 days" '+%Y-%m-%dT%H:%M:%SZ')
  for metric in CpuUtilization MemoryUtilization NetworksBytesIn NetworksBytesOut; do
    collect_metric "$metric" || :
  done
else
  printf '%s\n' 'Seven-day metrics UNKNOWN (preflight or missing private VM inputs).'
fi
printf '%s\n' 'Reclaim status is not established by hourly proxies; network bytes are not utilization percentages.'
printf '%s\n' 'Collection finished, not a gate pass. Missing SKU, currency, or data is not zero.' \
  'Attach the narrow Console confirmations in resource-budget.md for fields not verified by CLI.'
