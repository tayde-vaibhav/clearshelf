#!/usr/bin/env bash
# Run only the checks left unresolved by the first owner collection.
set +x
script_dir=$(CDPATH= cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd) || exit 1
exec bash "$script_dir/oci-cost-capacity.sh" --supplemental "$@"
